package org.rawedit.unitseditor.agent;

import java.io.File;
import java.io.IOException;
import java.util.List;

/**
 * What the tools need besides the project's files. Every method answers for the model, in short plain text.
 */
public interface AgentServices {

    /** The documentation for a tag, a Lua function or a question. */
    String documentation(String query, String kind) throws Exception;

    /** Problems of a document, one line each with its line number. Empty if there are none. */
    List<String> problems(File file, String text);

    /** Whether objects of a type can have a tag, as far as the documentation or the game's files tell. */
    boolean isKnownTag(String tag, String type);

    /** The names of the tags that objects of a type can have. */
    List<String> knownTags(String type);

    /** What a binary file contains: bones and materials of a model, size of a texture and so on. */
    String describe(File file) throws IOException;

    /** The names of the run configurations. */
    List<String> runConfigurations();

    /** The problems of the saved files of the whole mod, one line each. */
    List<String> modProblems() throws Exception;

    /** Starts the game. */
    String launch(String configuration) throws Exception;

    /** What EAW Advanced reports about the data of the whole mod as it is on disk. */
    String checkMod() throws Exception;
}
