package org.rawedit.unitseditor.agent;

import java.util.ArrayList;
import java.util.concurrent.TimeUnit;
import java.nio.file.Path;
import java.util.ResourceBundle;
import org.rawedit.unitseditor.problems.ProblemService;
import org.rawedit.unitseditor.Instance;
import org.rawedit.unitseditor.components.RunBar;
import org.rawedit.unitseditor.docs.ProjectValidator;
import org.rawedit.unitseditor.launcher.RunConfiguration;

import java.io.File;
import java.io.IOException;
import java.util.List;
import java.util.Locale;

/**
 * The services of the running editor.
 */
public final class EditorServices implements AgentServices {

    private final RunBar run;
    private final ProblemService problems;

    public EditorServices(RunBar run, ProblemService problems) {
        this.run = run;
        this.problems = problems;
    }

    @Override
    public List<String> modProblems() throws Exception {
        ResourceBundle texts = ResourceBundle.getBundle("org/rawedit/unitseditor/bundle/editors/docs", Locale.US,
                getClass().getClassLoader());
        Path data = Instance.project.data().toPath();
        List<String> lines = new ArrayList<>(problems.check().get(2, TimeUnit.MINUTES).stream().map(p ->
                "%s: %s%s: %s".formatted(p.severity(),
                p.file().toPath().startsWith(data) ? data.relativize(p.file().toPath()).toString().replace('\\', '/')
                        : p.file().getPath(), p.line() > 0 ? ":" + p.line() : "", p.message(texts))).toList());
        if (problems.isUnusedUnknown()) lines.add("INFO: " + texts.getString("problems.unused_unknown"));
        return lines;
    }

    @Override
    public String documentation(String query, String kind) {
        return AgentDocs.lookup(query, kind);
    }

    @Override
    public List<String> problems(File file, String text) {
        String name = file.getName().toLowerCase(Locale.ROOT);
        if (name.endsWith(".lua")) return AgentDocs.lines(ProjectValidator.validateLua(text), text);
        return name.endsWith(".xml") ? AgentDocs.lines(ProjectValidator.validate(text), text) : List.of();
    }

    @Override
    public boolean isKnownTag(String tag, String type) {
        return AgentDocs.isKnownTag(tag, type);
    }

    @Override
    public List<String> knownTags(String type) {
        return AgentDocs.tagsOf(type);
    }

    @Override
    public String describe(File file) throws IOException {
        return FileSummary.of(file);
    }

    @Override
    public List<String> runConfigurations() {
        return run.configurations().all().stream().map(RunConfiguration::name).toList();
    }

    @Override
    public String launch(String configuration) throws Exception {
        RunConfiguration chosen = run.configurations().find(configuration);
        if (chosen != null && chosen.start() == RunConfiguration.Start.CHECK) return checkMod();
        try {
            return run.startForAgent(configuration);
        } catch (IOException e) {
            throw new ToolException(e.getMessage());
        }
    }

    @Override
    public String checkMod() throws Exception {
        try {
            return run.runner().check(Instance.project.gameType());
        } catch (IOException e) {
            throw new ToolException(e.getMessage());
        }
    }
}
