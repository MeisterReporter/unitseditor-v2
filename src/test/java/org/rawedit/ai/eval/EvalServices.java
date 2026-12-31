package org.rawedit.ai.eval;

import org.rawedit.unitseditor.agent.AgentDocs;
import org.rawedit.unitseditor.agent.AgentServices;
import org.rawedit.unitseditor.docs.TagValidator;

import java.io.File;
import java.util.List;

/** The editor's services without its windows. */
final class EvalServices {

    private EvalServices() {
    }

    static AgentServices create() throws Exception {
        TagValidator validator = new TagValidator(TagValidator.Target.ORIGINAL);
        return new AgentServices() {
            @Override
            public String documentation(String query, String kind) {
                return AgentDocs.lookup(query, kind);
            }

            @Override
            public List<String> problems(File file, String text) {
                return file.getName().toLowerCase().endsWith(".xml") ? AgentDocs.lines(validator.validate(text), text) : List.of();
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
            public String describe(File file) throws java.io.IOException {
                return file.getName() + ", " + file.length() + " bytes";
            }

            @Override
            public List<String> runConfigurations() {
                return List.of();
            }

            @Override
            public List<String> modProblems() {
                return List.of("WARNING XML/Lost.xml: The game does not load it: no file list names it");
            }

            @Override
            public String checkMod() {
                return "Game objects: 3\n  Missing (1):\n    lost.xml";
            }

            @Override
            public String launch(String configuration) {
                return "Started.";
            }
        };
    }
}
