package org.rawedit.ai.rag;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * A single search result from either {@link BM25Index} or the embedding index.
 */
public record SearchResult(DocumentChunk chunk, float score, Source source) {

    public enum Source {BM25, EMBEDDING, FUSED}

    /**
     * Fuses BM25 and embedding results using Reciprocal Rank Fusion (RRF).
     *
     * <p>RRF combines two ranked lists into one without needing to normalize
     * scores from different systems. Each result's fused score is:</p>
     * <pre>score = Σ 1 / (k + rank_in_list)</pre>
     * where k=60 is a smoothing constant.
     *
     * @param bm25Results      ranked BM25 results (best first)
     * @param embeddingResults ranked embedding results (best first), may be empty
     * @param topK             how many fused results to return
     */
    public static List<SearchResult> fuse(List<SearchResult> bm25Results,
                                          List<SearchResult> embeddingResults,
                                          int topK) {
        final int K = 60;
        java.util.Map<String, float[]> scores = new java.util.LinkedHashMap<>();
        java.util.Map<String, DocumentChunk> chunkMap = new java.util.LinkedHashMap<>();

        // Accumulate RRF scores from BM25 list
        for (int rank = 0; rank < bm25Results.size(); rank++) {
            SearchResult r = bm25Results.get(rank);
            scores.computeIfAbsent(r.chunk().id, id -> new float[1])[0] += 1.0f / (K + rank + 1);
            chunkMap.put(r.chunk().id, r.chunk());
        }

        // Accumulate RRF scores from embedding list
        for (int rank = 0; rank < embeddingResults.size(); rank++) {
            SearchResult r = embeddingResults.get(rank);
            scores.computeIfAbsent(r.chunk().id, id -> new float[1])[0] += 1.0f / (K + rank + 1);
            chunkMap.put(r.chunk().id, r.chunk());
        }

        // Sort by fused score
        List<SearchResult> fused = new ArrayList<>();
        for (var entry : scores.entrySet()) {
            fused.add(new SearchResult(chunkMap.get(entry.getKey()),
                    entry.getValue()[0], Source.FUSED));
        }
        fused.sort(Comparator.comparingDouble(SearchResult::score).reversed());
        return fused.subList(0, Math.min(topK, fused.size()));
    }
}