package org.rawedit.ai.rag;

import javafx.application.Platform;
import javafx.stage.Window;
import org.json.JSONObject;
import org.rawedit.logging.Logger;
import org.rawedit.unitseditor.notifications.Notification;
import org.rawedit.unitseditor.notifications.NotificationManager;
import org.rawedit.unitseditor.settings.Language;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.ResourceBundle;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Stream;

/**
 * Orchestrates the full RAG pipeline:
 * <ol>
 *   <li>Scans {@code builtin/} and {@code user/} Markdown directories</li>
 *   <li>Detects changed/new files via SHA-256 hashes</li>
 *   <li>Chunks changed files via {@link MarkdownChunker}</li>
 *   <li>Indexes chunks in {@link BM25Index} and (if available) {@link VectorIndex}</li>
 *   <li>Persists the vector index and file hashes to disk</li>
 * </ol>
 *
 * <h2>Directory Layout</h2>
 * <pre>
 * {@code <knowledgeRoot>/}
 *   builtin/          ← shipped EaW documentation
 *   user/             ← user-added documents
 *
 * {@code <indexRoot>/}
 *   vector_index.json ← persisted embeddings
 *   file_hashes.json  ← SHA-256 per file for change detection
 * </pre>
 *
 * <h2>Thread Safety</h2>
 * {@link #initialize()} and {@link #search} can be called from any thread.
 * Do not call {@link #initialize()} concurrently.
 */
public class KnowledgeBase {

    public static final String BUILTIN_CATEGORY = "builtin";
    public static final String USER_CATEGORY = "user";

    private static final Logger log = Logger.getClientInstance();

    private final Path knowledgeRoot;
    private final Path indexRoot;

    private final MarkdownChunker markdownChunker = new MarkdownChunker();
    private final XmlDocChunker xmlDocChunker = new XmlDocChunker();
    private final BM25Index bm25 = new BM25Index();
    private final EmbeddingEngine embeddingEngine = new EmbeddingEngine();
    private VectorIndex vectorIndex;

    /**
     * SHA-256 hashes of all indexed files. Loaded/saved to disk.
     */
    private final Map<String, String> fileHashes = new ConcurrentHashMap<>();

    private boolean initialized = false;

    // ----------------
    // Constructor ----
    // ----------------

    /**
     * @param knowledgeRoot root directory containing {@code builtin/} and {@code user/} folders
     * @param indexRoot     directory where the persisted index files are stored
     */
    public KnowledgeBase(Path knowledgeRoot, Path indexRoot) {
        this.knowledgeRoot = knowledgeRoot;
        this.indexRoot = indexRoot;
    }

    // ----------------
    // Lifecycle ------
    // ----------------

    /**
     * Initializes the knowledge base. Should be called once on a background thread.
     *
     * <p>On first run: chunks all documents, builds BM25 index, attempts to initialize
     * the embedding engine and build the vector index, then persists everything.</p>
     *
     * <p>On subsequent runs: loads the persisted vector index, rebuilds BM25 from disk
     * (BM25 is always rebuilt in memory – it's fast), and re-indexes only changed files.</p>
     */
    public synchronized void initialize() throws IOException {
        if (initialized) return;

        // Notify if the initialization needs longer than expected
        if (!Window.getWindows().isEmpty()) {
            new Thread(() -> {
                try {
                    Thread.sleep(5000);
                } catch (InterruptedException e) {
                    log.error(e);
                    return;
                }
                if (!initialized) {
                    Platform.runLater(() -> {
                        ResourceBundle bundle = ResourceBundle.getBundle("org/rawedit/unitseditor/bundle/components",
                                Language.getLocale(), getClass().getClassLoader());
                        NotificationManager.getInstance().show(
                                new Notification(
                                        bundle.getString("copilot.notification.initializing.title"),
                                        bundle.getString("copilot.notification.initializing.content")
                                ).persistent()
                        );
                    });
                }
            }).start();
        }

        log.info("KnowledgeBase: Initializing...");

        // Try to start the embedding engine (optional – falls back to BM25-only)
        try {
            embeddingEngine.initialize();
        } catch (Exception e) {
            log.warning("KnowledgeBase: Embedding engine unavailable, using BM25 only. Reason: " + e.getMessage());
        }
        vectorIndex = new VectorIndex(embeddingEngine);

        // Load persisted data
        loadFileHashes();
        Map<String, float[]> embeddingCache = loadEmbeddingCache();

        // Scan all knowledge directories
        List<DocumentChunk> allChunks = new ArrayList<>();
        allChunks.addAll(scanDirectory(knowledgeRoot.resolve(BUILTIN_CATEGORY), BUILTIN_CATEGORY));
        allChunks.addAll(scanDirectory(knowledgeRoot.resolve(USER_CATEGORY), USER_CATEGORY));

        // Restore cached embeddings by chunk ID
        int restored = 0;
        for (DocumentChunk chunk : allChunks) {
            float[] cached = embeddingCache.get(chunk.id);
            if (cached != null) {
                chunk.embedding = cached;
                restored++;
            }
        }
        log.info("KnowledgeBase: Restored %d / %d embeddings from cache".formatted(restored, allChunks.size()));

        // Build BM25 index (always in-memory, fast)
        bm25.addAll(allChunks);

        // Build vector index – only embed chunks that have no cached embedding
        if (embeddingEngine.isInitialized()) {
            try {
                vectorIndex.addAll(allChunks); // VectorIndex.addAll skips chunks that already have embeddings
                List<DocumentChunk> newlyEmbedded = allChunks.stream()
                        .filter(c -> c.embedding != null)
                        .toList();
                if (newlyEmbedded.size() > restored) {
                    saveEmbeddingCache(allChunks);
                }
            } catch (Exception e) {
                log.error("KnowledgeBase: Failed to build vector index: " + e.getMessage());
                log.error(e);
            }
        }

        saveFileHashes();
        initialized = true;
        log.info("KnowledgeBase: Ready. BM25=%d chunks, Vector=%d chunks"
                .formatted(bm25.size(), vectorIndex.size()));
        Platform.runLater(() -> {
            ResourceBundle bundle = ResourceBundle.getBundle("org/rawedit/unitseditor/bundle/components",
                    Language.getLocale(), getClass().getClassLoader());
            NotificationManager.getInstance().show(
                    new Notification(
                            bundle.getString("copilot.notification.initialized.title"),
                            bundle.getString("copilot.notification.initialized.content")
                    ).duration(5000)
            );
        });
    }

    /**
     * Rescans all knowledge directories and re-indexes changed files. Call this after the user adds or modifies
     * documents.
     */
    public synchronized void refresh() throws IOException {
        log.info("KnowledgeBase: Refreshing...");
        bm25.clear();
        vectorIndex.clear();
        initialized = false;
        initialize();
    }

    // ----------------
    // Search ---------
    // ----------------

    /**
     * Searches the knowledge base and returns the top-K most relevant chunks.
     *
     * <p>If the embedding engine is available, results from BM25 and vector search
     * are fused using Reciprocal Rank Fusion. Otherwise only BM25 results are returned.</p>
     *
     * @param query the user's search query
     * @param topK  maximum number of results
     *
     * @return ranked list of matching chunks
     */
    public List<SearchResult> search(String query, int topK) {
        List<SearchResult> bm25Results = bm25.search(query, topK * 2);

        if (!embeddingEngine.isInitialized()) {
            return bm25Results.subList(0, Math.min(topK, bm25Results.size()));
        }

        try {
            List<SearchResult> vecResults = vectorIndex.search(query, topK * 2);
            return SearchResult.fuse(bm25Results, vecResults, topK);
        } catch (Exception e) {
            log.warning("KnowledgeBase: Vector search failed, using BM25 only: " + e.getMessage());
            return bm25Results.subList(0, Math.min(topK, bm25Results.size()));
        }
    }

    public boolean isInitialized() {
        return initialized;
    }

    // ----------------
    // File Scanning --
    // ----------------

    /**
     * Scans a directory recursively for {@code .md} and {@code .xml} documentation files. Returns chunks for all files,
     * using cached embeddings for unchanged files.
     */
    private List<DocumentChunk> scanDirectory(Path dir, String category) throws IOException {
        List<DocumentChunk> result = new ArrayList<>();
        if (!Files.exists(dir)) return result;

        try (Stream<Path> paths = Files.walk(dir)) {
            List<Path> docFiles = paths
                    .filter(Files::isRegularFile)
                    .filter(p -> {
                        String name = p.toString();
                        return name.endsWith(".md") || name.endsWith(".xml");
                    })
                    .toList();

            for (Path file : docFiles) {
                String hash = sha256(file);
                String relativePath = knowledgeRoot.relativize(file).toString().replace("\\", "/");

                boolean changed = !hash.equals(fileHashes.get(relativePath));
                fileHashes.put(relativePath, hash);

                List<DocumentChunk> chunks = chunkFile(file, category);

                if (!changed) {
                    restoreEmbeddings(chunks);
                }

                result.addAll(chunks);
            }
        }

        return result;
    }

    /**
     * Dispatches to the correct chunker based on file extension.
     */
    private List<DocumentChunk> chunkFile(Path file, String category) throws IOException {
        String name = file.toString();
        if (name.endsWith(".xml")) {
            return xmlDocChunker.chunk(file, category);
        } else {
            return markdownChunker.chunk(file, category);
        }
    }

    /**
     * Restores embeddings from the vector index for chunks that were loaded from disk. Matches by chunk ID.
     */
    private void restoreEmbeddings(List<DocumentChunk> chunks) {
        // The vector index already loaded embeddings from disk via VectorIndex.loadFromDisk
        // We just need to match by ID. This is handled in VectorIndex.addAll (skips if embedding != null).
        // No-op here – chunks will get their embeddings in VectorIndex.addAll.
    }

    // ----------------
    // Persistence ----
    // ----------------

    private void loadFileHashes() {
        Path hashFile = indexRoot.resolve("file_hashes.json");
        if (!Files.exists(hashFile)) return;
        try {
            JSONObject obj = new JSONObject(Files.readString(hashFile));
            for (String key : obj.keySet()) {
                fileHashes.put(key, obj.getString(key));
            }
            log.info("KnowledgeBase: Loaded %d file hashes".formatted(fileHashes.size()));
        } catch (IOException e) {
            log.warning("KnowledgeBase: Could not load file hashes: " + e.getMessage());
        }
    }

    private void saveFileHashes() {
        Path hashFile = indexRoot.resolve("file_hashes.json");
        try {
            Files.createDirectories(indexRoot);
            JSONObject obj = new JSONObject(fileHashes);
            Files.writeString(hashFile, obj.toString(2));
        } catch (IOException e) {
            log.warning("KnowledgeBase: Could not save file hashes: " + e.getMessage());
        }
    }

    /**
     * Loads the embedding cache from disk. Returns a map of chunk ID → embedding vector.
     */
    private Map<String, float[]> loadEmbeddingCache() {
        Path cacheFile = indexRoot.resolve("embedding_cache.json");
        Map<String, float[]> cache = new java.util.HashMap<>();
        if (!Files.exists(cacheFile)) return cache;
        try {
            JSONObject root = new JSONObject(Files.readString(cacheFile));
            for (String id : root.keySet()) {
                org.json.JSONArray arr = root.getJSONArray(id);
                float[] vec = new float[arr.length()];
                for (int i = 0; i < arr.length(); i++) vec[i] = (float) arr.getDouble(i);
                cache.put(id, vec);
            }
            log.info("KnowledgeBase: Loaded embedding cache with %d entries".formatted(cache.size()));
        } catch (IOException e) {
            log.warning("KnowledgeBase: Could not load embedding cache: " + e.getMessage());
        }
        return cache;
    }

    /**
     * Saves all chunk embeddings to disk as a flat ID → vector map.
     */
    private void saveEmbeddingCache(List<DocumentChunk> chunks) {
        Path cacheFile = indexRoot.resolve("embedding_cache.json");
        try {
            Files.createDirectories(indexRoot);
            JSONObject root = new JSONObject();
            for (DocumentChunk chunk : chunks) {
                if (chunk.embedding == null) continue;
                org.json.JSONArray arr = new org.json.JSONArray();
                for (float v : chunk.embedding) arr.put(v);
                root.put(chunk.id, arr);
            }
            Files.writeString(cacheFile, root.toString());
            log.info("KnowledgeBase: Saved embedding cache with %d entries".formatted(root.length()));
        } catch (IOException e) {
            log.warning("KnowledgeBase: Could not save embedding cache: " + e.getMessage());
        }
    }

    // ----------------
    // Hashing --------
    // ----------------

    private String sha256(Path file) throws IOException {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] bytes = Files.readAllBytes(file);
            return HexFormat.of().formatHex(digest.digest(bytes));
        } catch (Exception e) {
            throw new IOException("SHA-256 failed for " + file, e);
        }
    }
}