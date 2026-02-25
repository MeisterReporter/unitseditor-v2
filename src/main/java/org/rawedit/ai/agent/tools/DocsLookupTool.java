package org.rawedit.ai.agent.tools;

import org.json.JSONObject;
import org.rawedit.ai.agent.CopilotTool;
import org.rawedit.ai.rag.DocumentChunk;
import org.rawedit.ai.rag.KnowledgeBase;
import org.rawedit.ai.rag.SearchResult;
import org.rawedit.unitseditor.settings.Language;

import java.util.List;
import java.util.ResourceBundle;

/**
 * A {@link CopilotTool} that searches the EaW {@link KnowledgeBase} for relevant documentation and returns it as
 * context for the LLM.
 *
 * <p>The agent calls this tool when it needs specific technical information that
 * is not in its system prompt, such as XML attribute details, LUA function signatures, or modding guides.</p>
 *
 * <h2>Tool Call Example</h2>
 * <pre>{@code
 * <tool_call>
 *   <n>docs_lookup</n>
 *   <params>{"query": "Hardpoint Fire_Bone attribute", "max_results": 3}</params>
 * </tool_call>
 * }</pre>
 *
 * <h2>Integration</h2>
 * Register in {@code CopilotAgent.Builder}:
 * <pre>{@code
 * agent = new CopilotAgent.Builder(model)
 *     .registerTool(new DocsLookupTool(knowledgeBase))
 *     .build();
 * }</pre>
 */
public class DocsLookupTool implements CopilotTool {

    private static final int DEFAULT_MAX_RESULTS = 3;
    private static final int MAX_CHUNK_CHARS = 1500;

    private final KnowledgeBase knowledgeBase;

    public DocsLookupTool(KnowledgeBase knowledgeBase) {
        this.knowledgeBase = knowledgeBase;
    }

    @Override
    public String getName() {
        return "docs_lookup";
    }

    @Override
    public String getDescription() {
        return "Searches the Empire at War modding documentation for information about XML attributes, " +
                "LUA functions, unit properties, hardpoints, and modding guides. " +
                "Use this when you need specific technical details not covered in your base knowledge.";
    }

    @Override
    public String getParameterSchema() {
        return """
                {
                  "query": {
                    "type": "string",
                    "description": "Search query. Use specific technical terms for best results, e.g. 'Fire_Bone hardpoint attribute' or 'Register_Death_Event LUA'"
                  },
                  "max_results": {
                    "type": "integer",
                    "description": "Maximum number of documentation sections to return (1-5, default 3)",
                    "default": 3
                  }
                }""";
    }

    @Override
    public String getStatusMessage() {
        ResourceBundle bundle = ResourceBundle.getBundle("org/rawedit/unitseditor/bundle/components",
                Language.getLocale(), getClass().getClassLoader());
        return bundle.getString("copilot.tool.docs_lookup_tool");
    }

    @Override
    public boolean requiresConfirmation() {
        return false; // read-only
    }

    @Override
    public String execute(JSONObject params) throws Exception {
        String query = params.optString("query", "").trim();
        int maxResults = Math.min(5, Math.max(1, params.optInt("max_results", DEFAULT_MAX_RESULTS)));

        if (query.isEmpty()) {
            return "Error: 'query' parameter is required.";
        }

        if (!knowledgeBase.isInitialized()) {
            return "Documentation index is not yet ready. Please try again in a moment.";
        }

        List<SearchResult> results = knowledgeBase.search(query, maxResults);

        if (results.isEmpty()) {
            return "No documentation found for: \"" + query + "\". " +
                    "Try different search terms or check if the relevant documentation has been added.";
        }

        return formatResults(query, results);
    }

    // ----------------
    // Formatting -----
    // ----------------

    /**
     * Formats search results into a compact context block for the LLM. Truncates long chunks to stay within context
     * budget.
     */
    private String formatResults(String query, List<SearchResult> results) {
        StringBuilder sb = new StringBuilder();
        sb.append("## Documentation: ").append(query).append("\n\n");

        for (int i = 0; i < results.size(); i++) {
            SearchResult r = results.get(i);
            DocumentChunk chunk = r.chunk();

            sb.append("### ").append(i + 1).append(". ").append(chunk.title).append("\n");
            sb.append("*Source: ").append(chunk.sourcePath).append("*\n\n");

            String text = chunk.text;
            if (text.length() > MAX_CHUNK_CHARS) {
                text = text.substring(0, MAX_CHUNK_CHARS) + "\n... *(truncated)*";
            }
            sb.append(text).append("\n\n");

            if (i < results.size() - 1) {
                sb.append("---\n\n");
            }
        }

        return sb.toString();
    }
}