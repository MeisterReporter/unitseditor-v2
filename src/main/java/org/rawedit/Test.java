package org.rawedit;

import org.rawedit.ai.rag.DocumentChunk;
import org.rawedit.ai.rag.KnowledgeBase;
import org.rawedit.ai.rag.SearchResult;
import org.rawedit.unitseditor.Instance;
import org.rawedit.unitseditor.launcher.GameLauncher;
import org.rawedit.unitseditor.launcher.SteamGameLauncher;
import org.rawedit.unitseditor.parser.EaWLuaParser;
import org.rawedit.unitseditor.util.FuzzySearchUtil;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class Test {

    public static int textureIndex = 4;
    public static int tilesX = 16;
    public static int tilesY = 16;

    public static void main(String[] args) {
        retailTest();
    }

    private static void uvTest(String[] args) {
        int index = textureIndex;
        int totalTiles = tilesX * tilesY;
        index = Math.clamp(index, 0, totalTiles - 1);

        // Calculate tile position in grid
        int tileX = index % tilesX;
        int tileY = (index / tilesX);  // Flip Y (sprites start top-left)

        // Calculate UV offset and scale for this tile
        float tileWidth = 1.0f / (float) tilesX;
        float tileHeight = 1.0f / (float) tilesY;

        System.out.println("U " + (tileX * tileWidth * 2048));
        System.out.println("V " + (tileY * tileHeight * 2048));
    }

    private static final List<Pattern> TOOL_CALL_PATTERNS = List.of(
            // Canonical: <n>name</n><params>{...}</params>
            Pattern.compile("<tool_call>\\s*<n>(.*?)</n>\\s*<params>(.*?)</params>\\s*</tool_call>", Pattern.DOTALL),
            // Freeform: tool_name on its own line, then JSON (what small models often produce)
            Pattern.compile("<tool_call>\\s*([a-zA-Z_][a-zA-Z0-9_]*)\\s*(\\{.*?\\})\\s*<\\/tool_call>", Pattern.DOTALL),
            // Full JSON: {"name":"tool","parameters":{...}}
            Pattern.compile("<tool_call>\\s*([{].*?[}])\\s*</tool_call>", Pattern.DOTALL)
    );

    private static void toolCallPattern(String[] args) {
        String responseText = """
                <tool_call>
                docs_lookup
                {"query": "Fire_Bone hardpoint attribute", "max_results": 1}
                </tool_call>
                
                Waiting for the tool result...""";

        for (Pattern pattern : TOOL_CALL_PATTERNS) {
            Matcher matcher = pattern.matcher(responseText);
            System.out.println(matcher.find());
        }
    }

    private static void knowledgeBase() {
        try {
            String query = "Heavy Laser Hardpoint XML Example";
            KnowledgeBase base = new KnowledgeBase(
                    Instance.knowledge,
                    Instance.knowledgeIndex
            );
            base.initialize();
            List<SearchResult> result = base.search(query, 5);
            System.out.println("--- RESULTS ---");
            System.out.println(formatResults(query, result));
        } catch (IOException e) {
            e.printStackTrace();
        }
    }

    private static String formatResults(String query, List<SearchResult> results) {
        StringBuilder sb = new StringBuilder();
        sb.append("## Documentation: ").append(query).append("\n\n");

        for (int i = 0; i < results.size(); i++) {
            SearchResult r = results.get(i);
            DocumentChunk chunk = r.chunk();

            sb.append("### ").append(i + 1).append(". ").append(chunk.title).append("\n");
            sb.append("*Source: ").append(chunk.sourcePath).append("*\n\n");

            String text = chunk.text;
            if (text.length() > 1500) {
                text = text.substring(0, 1500) + "\n... *(truncated)*";
            }
            sb.append(text).append("\n\n");

            if (i < results.size() - 1) {
                sb.append("---\n\n");
            }
        }

        return sb.toString();
    }

    private static void fuzzySearch() {
        List<String> list = List.of("Generic_Star_Destroyer", "Star_Destroyer", "Legacy_II_Star_Destroyer",
                "Legacy_Star_Destroyer", "StarDestroyer", "Sternenzerstörer", "Venator", "Star_Defender");

        List<String> matches = FuzzySearchUtil.findMatches(list, "Imperial_Star_Destroyer", s -> s, 0.4);
        System.out.println(matches);
    }

    private static void forEachModification() {
        List<Integer> numbers = new ArrayList<>(List.of(1, 2, 3, 4, 5, 6, 7, 8, 9));
        List<Integer> remove = new ArrayList<>();
        for (int n : numbers) {
            System.out.println(n);
            remove.add(n);
        }
        numbers.removeAll(remove);
        System.out.println(numbers);
    }

    private static void luaTypeInference() {
        EaWLuaParser parser = new EaWLuaParser();

        // Example LUA code
        String luaCode =
                "obj = Find_First_Object(\"Archammer\")\n" +
                        "obj.Get_Bone_Position(bone)\n" +
                        "Find_First_Object(\"Archammer\").Get_Bone_Position(bone)\n" +
                        "\n" +
                        "player = Find_Player(\"EMPIRE\")\n" +
                        "credits = player.Get_Credits()\n" +
                        "\n" +
                        "units = Find_All_Objects_Of_Type(\"X-Wing_Squadron\")\n" +
                        "for _, unit in pairs(units) do\n" +
                        "    pos = unit.Get_Position()\n" +
                        "end\n";

        System.out.println("Analyzing LUA code:\n" + luaCode);
        System.out.println("\nType Inference Results:");
        System.out.println("=".repeat(60));

        parser.parse(luaCode);

        System.out.println(parser.generalizeExpression("unit.Get_Position()"));
    }

    private static void steamTest() {
        SteamGameLauncher launcher = new SteamGameLauncher();
        try {
            launcher.launchGame();
        } catch (SteamGameLauncher.GameLaunchException e) {
            throw new RuntimeException(e);
        }
    }

    private static void retailTest() {
        GameLauncher launcher = new GameLauncher();
        launcher.setGameDir("/home/meisterreporter/Programme/Star Wars - Empire At War Gold");
        launcher.setModPath("Mods/RAWEdit");
        launcher.launchGame();
    }

    private static double functionDefinition5b(double n) {
        return n == 1 ? 6 : (2 - (2 / n)) * functionDefinition5b(n - 1);
    }
}
