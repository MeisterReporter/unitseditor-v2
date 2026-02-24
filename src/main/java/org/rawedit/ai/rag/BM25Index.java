package org.rawedit.ai.rag;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * BM25 (Best Match 25) full-text index over {@link DocumentChunk}s.
 *
 * <p>BM25 is the industry-standard ranking algorithm used by Elasticsearch and Lucene.
 * It scores documents by term frequency (TF) and inverse document frequency (IDF), with length normalization. No
 * external dependencies required.</p>
 *
 * <p>Particularly effective for EaW documentation with precise technical terms like
 * {@code Fire_Bone}, {@code HARDPOINT_ISD_TURBOLASER}, {@code Space_Layer}, etc.</p>
 *
 * <h2>Parameters</h2>
 * <ul>
 *   <li>{@code k1 = 1.5} – term frequency saturation. Higher = more weight on rare terms.</li>
 *   <li>{@code b = 0.75} – length normalization. 1.0 = full normalization, 0.0 = none.</li>
 * </ul>
 */
public class BM25Index {

    private static final float K1 = 1.5f;
    private static final float B = 0.75f;

    /**
     * All indexed chunks, in insertion order.
     */
    private final List<DocumentChunk> chunks = new ArrayList<>();

    /**
     * Inverted index: term → list of (chunkIndex, termFrequency).
     */
    private final Map<String, List<int[]>> invertedIndex = new HashMap<>();

    /**
     * Number of terms per chunk (for length normalization).
     */
    private final List<Integer> chunkLengths = new ArrayList<>();

    /**
     * Average chunk length across the corpus.
     */
    private float avgChunkLength = 0;

    // ----------------
    // Indexing -------
    // ----------------

    /**
     * Adds a chunk to the index.
     */
    public void add(DocumentChunk chunk) {
        int idx = chunks.size();
        chunks.add(chunk);

        List<String> terms = tokenize(chunk.text + " " + chunk.title);
        chunkLengths.add(terms.size());

        // Update average length incrementally
        avgChunkLength = ((avgChunkLength * idx) + terms.size()) / (idx + 1);

        // Build term frequency map for this chunk
        Map<String, Integer> tf = new HashMap<>();
        for (String term : terms) {
            tf.merge(term, 1, Integer::sum);
        }

        // Update inverted index
        for (Map.Entry<String, Integer> entry : tf.entrySet()) {
            invertedIndex
                    .computeIfAbsent(entry.getKey(), k -> new ArrayList<>())
                    .add(new int[]{idx, entry.getValue()});
        }
    }

    /**
     * Adds multiple chunks at once.
     */
    public void addAll(List<DocumentChunk> newChunks) {
        for (DocumentChunk chunk : newChunks) {
            add(chunk);
        }
    }

    /**
     * Clears the entire index.
     */
    public void clear() {
        chunks.clear();
        invertedIndex.clear();
        chunkLengths.clear();
        avgChunkLength = 0;
    }

    // ----------------
    // Search ---------
    // ----------------

    /**
     * Returns the top-K chunks ranked by BM25 score for the given query.
     *
     * @param query raw user query string
     * @param topK  maximum number of results to return
     *
     * @return ranked list of {@link SearchResult}s, best first
     */
    public List<SearchResult> search(String query, int topK) {
        if (chunks.isEmpty() || query == null || query.isBlank()) return List.of();

        List<String> queryTerms = tokenize(query);
        int N = chunks.size();
        float[] scores = new float[N];

        for (String term : queryTerms) {
            List<int[]> postings = invertedIndex.get(term);
            if (postings == null) continue;

            // IDF component
            float idf = (float) Math.log(1.0 + (N - postings.size() + 0.5) / (postings.size() + 0.5));

            for (int[] posting : postings) {
                int docIdx = posting[0];
                float tf = posting[1];
                float docLen = chunkLengths.get(docIdx);

                // BM25 TF component with length normalization
                float tfNorm = (tf * (K1 + 1)) / (tf + K1 * (1 - B + B * (docLen / avgChunkLength)));
                scores[docIdx] += idf * tfNorm;
            }
        }

        // Collect non-zero results and sort
        List<SearchResult> results = new ArrayList<>();
        for (int i = 0; i < N; i++) {
            if (scores[i] > 0) {
                results.add(new SearchResult(chunks.get(i), scores[i], SearchResult.Source.BM25));
            }
        }

        results.sort(Comparator.comparingDouble(SearchResult::score).reversed());
        return results.subList(0, Math.min(topK, results.size()));
    }

    public int size() {
        return chunks.size();
    }

    // ----------------
    // Tokenization ---
    // ----------------

    /**
     * Tokenizes text into lowercase terms, splitting on whitespace and punctuation but preserving underscore-joined
     * technical identifiers like {@code Fire_Bone}.
     */
    static List<String> tokenize(String text) {
        if (text == null || text.isBlank()) return List.of();

        List<String> tokens = new ArrayList<>();
        // Split on whitespace and most punctuation, but keep underscores and hyphens inside words
        String[] raw = text.toLowerCase().split("[\\s,;:.<>()\\[\\]{}\"'`|/\\\\=+*!?@#$%^&]+");

        for (String token : raw) {
            String t = token.strip();
            if (t.length() > 1) {
                tokens.add(t);
                // Also index sub-tokens split by underscore for partial matching
                // e.g. "fire_bone" → also indexes "fire" and "bone"
                if (t.contains("_")) {
                    for (String sub : t.split("_")) {
                        if (sub.length() > 1) tokens.add(sub);
                    }
                }
            }
        }

        return tokens;
    }
}