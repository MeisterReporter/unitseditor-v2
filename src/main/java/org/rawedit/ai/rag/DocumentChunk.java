package org.rawedit.ai.rag;

import org.json.JSONObject;

/**
 * A single chunk of documentation text, ready for indexing and retrieval.
 *
 * <p>Each chunk corresponds to one section of a Markdown document (typically
 * a heading + its content), trimmed to a maximum token budget.</p>
 */
public class DocumentChunk {

    /**
     * Unique identifier: {@code "<sourceFile>#<chunkIndex>"}.
     */
    public final String id;

    /**
     * The raw Markdown text of this chunk.
     */
    public final String text;

    /**
     * Display title (the Markdown heading, or filename if no heading).
     */
    public final String title;

    /**
     * Relative path to the source document within the knowledge base.
     */
    public final String sourcePath;

    /**
     * Category tag for filtering: {@code "builtin"} or {@code "user"}.
     */
    public final String category;

    /**
     * Dense embedding vector, or {@code null} if not yet computed.
     */
    public float[] embedding;

    public DocumentChunk(String id, String text, String title, String sourcePath, String category) {
        this.id = id;
        this.text = text;
        this.title = title;
        this.sourcePath = sourcePath;
        this.category = category;
        this.embedding = null;
    }

    // ----------------
    // Serialization --
    // ----------------

    public JSONObject toJson() {
        JSONObject obj = new JSONObject();
        obj.put("id", id);
        obj.put("text", text);
        obj.put("title", title);
        obj.put("sourcePath", sourcePath);
        obj.put("category", category);
        if (embedding != null) {
            org.json.JSONArray arr = new org.json.JSONArray();
            for (float v : embedding) arr.put(v);
            obj.put("embedding", arr);
        }
        return obj;
    }

    public static DocumentChunk fromJson(JSONObject obj) {
        DocumentChunk chunk = new DocumentChunk(
                obj.getString("id"),
                obj.getString("text"),
                obj.getString("title"),
                obj.getString("sourcePath"),
                obj.getString("category")
        );
        if (obj.has("embedding")) {
            org.json.JSONArray arr = obj.getJSONArray("embedding");
            chunk.embedding = new float[arr.length()];
            for (int i = 0; i < arr.length(); i++) {
                chunk.embedding[i] = (float) arr.getDouble(i);
            }
        }
        return chunk;
    }

    @Override
    public String toString() {
        return "DocumentChunk{id='%s', title='%s', source='%s'}".formatted(id, title, sourcePath);
    }
}