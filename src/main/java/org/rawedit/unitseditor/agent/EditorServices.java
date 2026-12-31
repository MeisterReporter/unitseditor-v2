package org.rawedit.unitseditor.agent;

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

    public EditorServices(RunBar run) {
        this.run = run;
    }

    @Override
    public String documentation(String query, String kind) {
        return AgentDocs.lookup(query, kind);
    }

    @Override
    public List<String> problems(File file, String text) {
        return file.getName().toLowerCase(Locale.ROOT).endsWith(".xml")
                ? AgentDocs.lines(ProjectValidator.validate(text), text) : List.of();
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
