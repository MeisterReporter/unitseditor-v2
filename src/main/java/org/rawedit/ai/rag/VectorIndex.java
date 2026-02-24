package org.rawedit.ai.rag;

import javafx.application.Platform;
import javafx.stage.Window;
import org.json.JSONArray;
import org.json.JSONObject;
import org.rawedit.logging.Logger;
import org.rawedit.unitseditor.notifications.ProgressNotification;
import org.rawedit.unitseditor.notifications.ProgressNotificationManager;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Dense vector index for semantic similarity search over {@link DocumentChunk}s.
 *
 * <p>Uses cosine similarity computed via {@link EmbeddingEngine#cosineSimilarity}.
 * The index is persisted to disk as JSON so embeddings survive application restarts.</p>
 *
 * <p>Only available when {@link EmbeddingEngine#isInitialized()} returns {@code true}.
 * Falls back gracefully – {@link KnowledgeBase} will use BM25-only results if the embedding engine is unavailable.</p>
 */
public class VectorIndex {

    private static final Logger log = Logger.getClientInstance();

    private final List<DocumentChunk> chunks = new ArrayList<>();
    private final EmbeddingEngine engine;

    public VectorIndex(EmbeddingEngine engine) {
        this.engine = engine;
    }

    // ----------------
    // Indexing -------
    // ----------------

    /**
     * Embeds and indexes a chunk. Skips chunks that already have an embedding set.
     */
    public void add(DocumentChunk chunk) throws Exception {
        if (!engine.isInitialized()) return;
        if (chunk.embedding == null) {
            chunk.embedding = engine.embed(chunk.text + " " + chunk.title);
        }
        chunks.add(chunk);
    }

    /**
     * Batch-embeds and indexes a list of chunks. More efficient than repeated {@link #add}.
     */
    public void addAll(List<DocumentChunk> newChunks) throws Exception {
        if (!engine.isInitialized() || newChunks.isEmpty()) return;

        // Only embed chunks that don't have embeddings yet
        List<DocumentChunk> toEmbed = newChunks.stream()
                .filter(c -> c.embedding == null)
                .toList();

        if (!toEmbed.isEmpty()) {
            log.info("Creating Vector Index for %d Chunks".formatted(newChunks.size()));
            AtomicReference<ProgressNotification> notification = new AtomicReference<>();
            if (!Window.getWindows().isEmpty()) Platform.runLater(() -> {
                notification.set(ProgressNotificationManager.getInstance()
                        .createNotification(VectorIndex.class.getSimpleName(), "Creating Vector Index..."));
                if (notification.get() != null) notification.get().setIndeterminate(false);
            });
            for (int i = 0; i < toEmbed.size(); i++) {
                DocumentChunk chunk = toEmbed.get(i);
                chunk.embedding = engine.embed(chunk.text + " " + chunk.title);
                if ((i + 1) % 100 == 0) {
                    if (notification.get() != null && !Window.getWindows().isEmpty()) {
                        final float p = i / (float) toEmbed.size();
                        final int step = i + 1;
                        Platform.runLater(() -> {
                            notification.get().setMessage("%d/%d Chunks".formatted(step, toEmbed.size()));
                            notification.get().setProgress(p);
                        });
                    }
                }
            }
            log.success("Done");
            if (!Window.getWindows().isEmpty()) Platform.runLater(
                    () -> ProgressNotificationManager.getInstance().removeNotification(notification.get().getId())
            );
        }

        chunks.addAll(newChunks);
    }

    public void clear() {
        chunks.clear();
    }

    public int size() {
        return chunks.size();
    }

    // ----------------
    // Search ---------
    // ----------------

    /**
     * Returns the top-K chunks by cosine similarity to the query embedding.
     *
     * @param query the raw query string (will be embedded on-the-fly)
     * @param topK  maximum results
     *
     * @return ranked list of {@link SearchResult}s, best first
     */
    public List<SearchResult> search(String query, int topK) throws Exception {
        if (!engine.isInitialized() || chunks.isEmpty()) return List.of();

        float[] queryVec = engine.embed(query);
        List<SearchResult> results = new ArrayList<>();

        for (DocumentChunk chunk : chunks) {
            if (chunk.embedding == null) continue;
            float sim = EmbeddingEngine.cosineSimilarity(queryVec, chunk.embedding);
            if (sim > 0.1f) { // Minimum threshold to filter noise
                results.add(new SearchResult(chunk, sim, SearchResult.Source.EMBEDDING));
            }
        }

        results.sort(Comparator.comparingDouble(SearchResult::score).reversed());
        return results.subList(0, Math.min(topK, results.size()));
    }

    // ----------------
    // Persistence ----
    // ----------------

    /**
     * Saves all indexed chunks (including their embeddings) to a JSON file.
     *
     * @param path target file path (will be created or overwritten)
     */
    public void saveToDisk(Path path) throws IOException {
        JSONArray arr = new JSONArray();
        for (DocumentChunk chunk : chunks) {
            arr.put(chunk.toJson());
        }

        JSONObject root = new JSONObject();
        root.put("version", 1);
        root.put("count", chunks.size());
        root.put("chunks", arr);

        Files.createDirectories(path.getParent());
        Files.writeString(path, root.toString(2));
        log.info("VectorIndex: Saved %d chunks to %s".formatted(chunks.size(), path));
    }

    /**
     * Loads chunks from a previously saved JSON file. Chunks with saved embeddings skip re-embedding.
     *
     * @param path source file path
     */
    public void loadFromDisk(Path path) throws IOException {
        if (!Files.exists(path)) return;

        String json = Files.readString(path);
        JSONObject root = new JSONObject(json);
        JSONArray arr = root.getJSONArray("chunks");

        chunks.clear();
        for (int i = 0; i < arr.length(); i++) {
            chunks.add(DocumentChunk.fromJson(arr.getJSONObject(i)));
        }
        log.info("VectorIndex: Loaded %d chunks from %s".formatted(chunks.size(), path));
    }
}