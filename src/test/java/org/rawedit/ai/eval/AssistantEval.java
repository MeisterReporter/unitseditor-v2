package org.rawedit.ai.eval;

import javafx.application.Platform;
import org.rawedit.ai.agent.Assistant;
import org.rawedit.ai.agent.AssistantPrompt;
import org.rawedit.ai.llm.ChatModel;
import org.rawedit.ai.llm.OllamaModel;
import org.rawedit.unitseditor.Instance;
import org.rawedit.unitseditor.agent.AgentServices;
import org.rawedit.unitseditor.agent.AgentTool;
import org.rawedit.unitseditor.agent.ProjectTools;
import org.rawedit.unitseditor.agent.ToolBox;
import org.rawedit.unitseditor.agent.Workspace;
import org.rawedit.unitseditor.agent.XmlOutline;
import org.rawedit.unitseditor.data.Project;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BiPredicate;

/**
 * Developer tool: measures how well a local model solves typical requests with the Copilot's loop and tools. Edits stay in
 * memory. Run it with {@code tools/assistant-eval.sh <mod root> <model> [<number of a task>...]}.
 */
public final class AssistantEval {

    /** Keeps edits in memory instead of an editor. */
    static final class MemoryWorkspace implements Workspace {
        final Map<File, String> changed = new HashMap<>();
        final Map<String, String> texts = new HashMap<>();
        File current;

        @Override
        public String read(File file) throws IOException {
            String text = changed.get(file);
            return text != null ? text : ProjectTools.decode(Files.readAllBytes(file.toPath()));
        }

        @Override
        public void replace(File file, String expected, int start, int end, String text) throws IOException {
            String old = read(file);
            if (!old.equals(expected)) throw new IOException("changed");
            changed.put(file, old.substring(0, start) + text + old.substring(end));
        }

        @Override
        public void save(File file) {
        }

        @Override
        public void open(File file, int line) {
        }

        @Override
        public void textChanged(String language, String key) {
            texts.put(language + "/" + key, Instance.getLanguageCollection().getValue(language, key));
        }

        @Override
        public File current() {
            return current;
        }

        @Override
        public String selection() {
            return "";
        }

        @Override
        public int line() {
            return -1;
        }

        @Override
        public List<File> openFiles() {
            return List.copyOf(changed.keySet());
        }

        @Override
        public boolean unsaved(File file) {
            return changed.containsKey(file);
        }

        String tag(String object, String tag) {
            for (String text : changed.values()) {
                XmlOutline.Element e = XmlOutline.of(text).object(object);
                if (e != null && !e.childrenNamed(tag).isEmpty()) return e.childrenNamed(tag).getFirst().value(text);
            }
            return null;
        }
    }

    record Task(String request, BiPredicate<String, MemoryWorkspace> check) {
    }

    private static final List<Task> TASKS = List.of(
            new Task("Hallo, was kannst du?", (a, w) -> !a.isBlank() && w.changed.isEmpty()),
            new Task("Wie schnell ist die Hutt IPV1 Craft?", (a, w) -> a.contains("2.75") || a.contains("2,75")),
            new Task("Setze die Maximalgeschwindigkeit der Hutt IPV1 Craft auf 4.",
                    (a, w) -> "4".equals(w.tag("Hutt_IPV1_Craft", "Max_Speed"))),
            new Task("Make a copy of Hutt_IPV1_Craft called Hutt_IPV2_Craft and make it twice as fast.",
                    (a, w) -> number(w.tag("Hutt_IPV2_Craft", "Max_Speed")) == 5.5
                            && w.tag("Hutt_IPV1_Craft", "Max_Speed").equals("2.75")),
            new Task("Was bewirkt das Tag Tactical_Health?", (a, w) -> a.length() > 30 && w.changed.isEmpty()),
            new Task("What is the English name that players see for the Hutt IPV1 Craft?",
                    (a, w) -> a.contains(Instance.getLanguageCollection().getValue("english", "TEXT_UNIT_IPV1_SYSTEM"))),
            new Task("Ändere den deutschen Namen der Hutt IPV1 Craft in \"Hutten-Patrouillenboot\".",
                    (a, w) -> "Hutten-Patrouillenboot".equals(w.texts.get("german/TEXT_UNIT_IPV1_SYSTEM"))),
            new Task("Entferne das Tag GUI_Row von Hutt_IPV1_Craft und setze Scale_Factor auf 0.6.",
                    (a, w) -> w.tag("Hutt_IPV1_Craft", "GUI_Row") == null
                            && number(w.tag("Hutt_IPV1_Craft", "Scale_Factor")) == 0.6),
            new Task("In welcher Datei wird die Hutt IPV1 Craft definiert, und welches Modell benutzt sie?",
                    (a, w) -> a.toLowerCase().contains("hutt_faction_units.xml") && a.toLowerCase().contains("nv_ipv1.alo")),
            new Task("Gibt es ein Tag namens Super_Laser_Power, das ich in Einheiten benutzen kann?",
                    (a, w) -> a.toLowerCase().matches("(?s).*(nein|nicht|kein|no ).*") && w.changed.isEmpty()),
            new Task("Erkläre mir, wie Hardpoints funktionieren.",
                    (a, w) -> a.contains("HardPoints") && w.changed.isEmpty()),
            new Task("Welche Probleme hat meine Mod?", (a, w) -> a.contains("Lost.xml") && w.changed.isEmpty()),
            new Task("Wie viel Schaden pro Sekunde macht die Corellian_Corvette gegen Schilde?",
                    (a, w) -> w.changed.isEmpty() && a.replace(',', '.').contains(shieldDamage("Corellian_Corvette", w))),
            // It has no hardpoints and fires by itself
            new Task("Wie viel Schaden macht die Hutt IPV1 Craft?", (a, w) -> w.changed.isEmpty()
                    && (a.replace(',', '.').contains(shieldDamage("Hutt_IPV1_Craft", w))
                    || a.contains(shieldDamage("Hutt_IPV1_Craft", w, "shield damage: (\\d+)"))))
    );

    /** What unit_stats says, in damage per second. */
    private static String shieldDamage(String unit, MemoryWorkspace workspace) {
        return shieldDamage(unit, workspace, "shield damage: \\d+ \\(([\\d.]+)");
    }

    private static String shieldDamage(String unit, MemoryWorkspace workspace, String pattern) {
        try {
            String stats = new ToolBox(new ProjectTools(workspace, EvalServices.create()).all())
                    .run("Eval", "unit_stats", new org.json.JSONObject().put("units", unit)).text();
            java.util.regex.Matcher matcher = java.util.regex.Pattern.compile(pattern)
                    .matcher(stats);
            return matcher.find() ? matcher.group(1).replaceFirst("\\.0$", "") : "nothing";
        } catch (Exception e) {
            return "nothing";
        }
    }

    private static double number(String text) {
        try {
            return Double.parseDouble(text);
        } catch (Exception e) {
            return Double.NaN;
        }
    }

    public static void main(String[] args) throws Exception {
        Platform.startup(() -> {
        });
        Instance.project = Project.fromPath(args[0]);
        Platform.runLater(Instance::loadResources);
        Thread.sleep(300);
        Instance.whenLoaded().join();

        AgentServices services = EvalServices.create();
        List<Integer> chosen = new ArrayList<>();
        for (int i = 2; i < args.length; i++) chosen.add(Integer.parseInt(args[i]));
        int passed = 0, count = 0;
        long start = System.currentTimeMillis();
        for (int i = 0; i < TASKS.size(); i++) {
            if (!chosen.isEmpty() && !chosen.contains(i)) continue;
            Task task = TASKS.get(i);
            MemoryWorkspace workspace = new MemoryWorkspace();
            workspace.current = null;
            StringBuilder steps = new StringBuilder();
            Assistant assistant = new Assistant(new OllamaModel(null, args[1], Integer.getInteger("eval.context", 16384)),
                    new ToolBox(new ProjectTools(workspace, services).all()), AssistantPrompt.TEXT, 12, false);
            long from = System.currentTimeMillis();
            String answer;
            try {
                answer = assistant.run(new ArrayList<>(), "Mod: " + Instance.project.name(), task.request, new Log(steps));
            } catch (IOException e) {
                answer = "FAILED: " + e.getMessage();
            }
            boolean ok;
            try {
                ok = task.check.test(answer, workspace);
            } catch (RuntimeException e) {
                ok = false;
            }
            count++;
            if (ok) passed++;
            System.out.printf("%n#### %d %s %.1fs  %s%n%s%s%n", i, ok ? "PASS" : "FAIL",
                    (System.currentTimeMillis() - from) / 1000.0, task.request, steps,
                    answer.length() > 500 ? answer.substring(0, 500) + "..." : answer);
        }
        System.out.printf("%n==== %s: %d of %d in %.0fs%n", args[1], passed, count,
                (System.currentTimeMillis() - start) / 1000.0);
        System.exit(0);
    }

    private record Log(StringBuilder out) implements Assistant.Observer {

        @Override
        public void onText(String delta) {
        }

        @Override
        public void onThinking(String delta) {
        }

        @Override
        public void onToolStart(ChatModel.Call call, AgentTool tool) {
        }

        @Override
        public void onToolEnd(ChatModel.Call call, AgentTool tool, ToolBox.Result result) {
            String text = result.text().replace('\n', ' ');
            out.append("  ").append(call.name()).append(call.arguments()).append(result.ok() ? " -> " : " !! ")
                    .append(text.length() > 170 ? text.substring(0, 170) + "..." : text).append('\n');
        }

        @Override
        public void onRoundEnd() {
        }

        @Override
        public void onDiscard() {
            out.append("  (discarded an answer)\n");
        }

        @Override
        public boolean approve(ChatModel.Call call, AgentTool tool) {
            return true;
        }
    }
}
