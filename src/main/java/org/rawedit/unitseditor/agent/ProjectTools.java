package org.rawedit.unitseditor.agent;

import java.util.TreeSet;
import org.rawedit.unitseditor.settings.UnitEditorSettings;
import org.rawedit.unitseditor.hardpoints.projectiles.damage.types.DATypeData;
import org.rawedit.unitseditor.hardpoints.projectiles.damage.Damage;
import org.rawedit.unitseditor.components.editors.unit.UnitSummary;
import org.rawedit.unitseditor.components.editors.form.Inheritance;
import org.apache.commons.io.FilenameUtils;
import org.rawedit.unitseditor.Instance;
import org.rawedit.unitseditor.agent.AgentTool.Effect;
import org.rawedit.unitseditor.agent.AgentTool.Type;
import org.rawedit.unitseditor.agent.XmlOutline.Element;
import org.rawedit.unitseditor.data.IdentifierEntry;
import org.rawedit.unitseditor.data.Project;
import org.rawedit.unitseditor.petroglyph.files.dat.DATLanguageCollection;
import org.rawedit.unitseditor.petroglyph.files.dat.file.DATFile;
import org.rawedit.unitseditor.unit.XmlEdits;
import org.rawedit.unitseditor.util.file.FileUtil;
import org.rawedit.unitseditor.util.file.TextFile;
import org.rawedit.unitseditor.vfs.DataTier;
import org.rawedit.unitseditor.vfs.ResourceCache;
import org.rawedit.unitseditor.vfs.ResourceIndex;
import org.rawedit.unitseditor.vfs.ResourceLocation;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The tools of the assistants. The texts are written for small models: few tools with plain names, compact results and
 * errors that say what to do next.
 */
public final class ProjectTools {

    private static final Set<String> TEXT_TYPES = Set.of("xml", "lua", "txt", "fx", "fxh", "json", "md");
    private static final int MAX_RESULT = 9000;
    private static final int DEFAULT_LINES = 120;
    private static final Pattern LINE_NUMBER = Pattern.compile("(?m)^\\s*\\d+[:|] ?");

    private final Workspace workspace;
    private final AgentServices services;

    public ProjectTools(Workspace workspace, AgentServices services) {
        this.workspace = workspace;
        this.services = services;
    }

    public List<AgentTool> all() {
        return List.of(
                new AgentTool("project_info", Effect.READ, "The opened mod, where its game data comes from, the file and "
                        + "line the user is looking at, and the files with unsaved changes.")
                        .does(a -> projectInfo()),

                new AgentTool("find_object", Effect.READ, "Find units, hardpoints, projectiles, factions and all other "
                        + "XML objects by name or a part of it. Returns the exact names and their files.")
                        .required("object", Type.STRING, "Name or part of it, e.g. star destroyer")
                        .does(a -> findObject(a.line("object"))),

                new AgentTool("get_object", Effect.READ, "Read the tags and values of one XML object, e.g. a unit.")
                        .required("object", Type.STRING, "Name of the object")
                        .optional("tags", Type.STRING, "", "Only these tags, separated by commas. Empty for all.")
                        .does(a -> getObject(a.line("object"), a.line("tags"))),

                new AgentTool("set_tag", Effect.EDIT, "Set the value of one tag of an XML object. Adds the tag if the "
                        + "object does not have it. The change appears unsaved in the editor.")
                        .required("object", Type.STRING, "Name of the object")
                        .required("tag", Type.STRING, "Tag name, e.g. Max_Speed")
                        .required("value", Type.STRING, "New value. For a relative change write *2, /2, +10% or -10%, "
                                + "it is calculated from the current value")
                        .does(a -> setTag(a.line("object"), a.line("tag"), a.line("value"), false)),

                new AgentTool("remove_tag", Effect.EDIT, "Delete one tag of an XML object. The change appears unsaved in "
                        + "the editor.")
                        .required("object", Type.STRING, "Name of the object")
                        .required("tag", Type.STRING, "Tag name, e.g. GUI_Row")
                        .does(a -> setTag(a.line("object"), a.line("tag"), "", true)),

                new AgentTool("copy_object", Effect.EDIT, "Create a new XML object as a copy of an existing one, in the "
                        + "same file or another one of the mod.")
                        .required("object", Type.STRING, "Name of the object to copy")
                        .required("new_name", Type.STRING, "Name of the new object, without spaces")
                        .optional("path", Type.STRING, "", "File for the new object. Empty for the source's file.")
                        .does(a -> copyObject(a.line("object"), a.line("new_name"), a.line("path"))),

                new AgentTool("unit_stats", Effect.READ, "Damage per second (DPS), total damage and health of units "
                        + "including all their hardpoints and weapons, for questions about strength and balancing. "
                        + "Compares several units. Never calculate damage yourself.")
                        .required("units", Type.STRING, "Names of the units, separated by commas")
                        .optional("seconds", Type.INTEGER, 60, "How long the units shoot")
                        .optional("armor_type", Type.STRING, Damage.DEFAULT_ARMOR, "Armor_Type of the target, only if asked for")
                        .optional("shield_type", Type.STRING, Damage.DEFAULT_SHIELD, "Shield_Armor_Type of the target, only if asked for")
                        .does(a -> unitStats(a.line("units"), a.number("seconds"), a.line("armor_type"), a.line("shield_type"))),

                new AgentTool("lookup_docs", Effect.READ, "Documentation of XML tags, Lua functions and modding topics. "
                        + "Use it before you use a tag or function you are not sure about.")
                        .required("query", Type.STRING, "Tag name, function name or question")
                        .optional("kind", Type.STRING, "any", "Where to search", "any", "xml", "lua", "guide")
                        .does(a -> limit(services.documentation(a.line("query"), a.line("kind")))),

                new AgentTool("search_text", Effect.READ, "Search the content of the mod's and the game's XML, Lua and "
                        + "text files. Returns file, line number and line.")
                        .required("query", Type.STRING, "Text to find, without case")
                        .optional("path", Type.STRING, "", "Only below this folder or file, e.g. XML or Scripts/AI")
                        .does(a -> searchText(a.text("query"), a.line("path"))),

                new AgentTool("find_files", Effect.READ, "Find files of the mod and the game by a part of their path, "
                        + "e.g. a model, texture or script. Also finds files inside of MEG archives.")
                        .required("path", Type.STRING, "Part of the path; * stands for any text, e.g. *.lua")
                        .does(a -> findFiles(a.line("path"))),

                new AgentTool("read_file", Effect.READ, "Read a text file with line numbers.")
                        .required("path", Type.STRING, "Path as returned by other tools, e.g. XML/SpaceUnits.xml")
                        .optional("line", Type.INTEGER, 1, "First line")
                        .optional("lines", Type.INTEGER, DEFAULT_LINES, "Number of lines, at most 400")
                        .does(a -> readFile(a.line("path"), a.number("line"), a.number("lines"))),

                new AgentTool("edit_file", Effect.EDIT, "Replace a passage of a text file of the mod. The change appears "
                        + "unsaved in the editor. For values of XML objects use set_tag.")
                        .required("path", Type.STRING, "Path of the file")
                        .required("old_text", Type.STRING, "The passage to replace, copied exactly from the file and "
                                + "long enough to occur only once")
                        .required("new_text", Type.STRING, "The new passage")
                        .does(a -> editFile(a.line("path"), a.text("old_text"), a.text("new_text"))),

                new AgentTool("create_file", Effect.COMMIT, "Create a new text file in the mod.")
                        .required("path", Type.STRING, "Path of the new file, e.g. Scripts/AI/MyPlan.lua")
                        .required("content", Type.STRING, "The whole content")
                        .does(a -> createFile(a.line("path"), a.text("content"))),

                new AgentTool("copy_to_mod", Effect.COMMIT, "Copy a file of the game or a base mod into the mod, so that "
                        + "it replaces the original and can be edited.")
                        .required("path", Type.STRING, "Path of the file, e.g. XML/GameConstants.xml")
                        .does(a -> copyToMod(a.line("path"))),

                new AgentTool("save_file", Effect.COMMIT, "Save a file with unsaved changes to disk.")
                        .required("path", Type.STRING, "Path of the file")
                        .does(a -> {
                            File file = own(a.line("path"));
                            workspace.save(file);
                            return "Saved " + pathOf(file) + ".";
                        }),

                new AgentTool("check_file", Effect.READ, "Check an XML or Lua file for mistakes: syntax, unknown tags, "
                        + "wrong values and references to objects that do not exist.")
                        .required("path", Type.STRING, "Path of the file")
                        .does(a -> checkFile(a.line("path"))),

                new AgentTool("list_problems", Effect.READ, "The problems of all saved files of the mod: mistakes, "
                        + "names that do not exist, missing textures, files nothing uses.")
                        .optional("query", Type.STRING, "", "Only problems that contain this text, e.g. a file name "
                                + "or 'unused'")
                        .does(a -> modProblems(a.line("query"))),

                new AgentTool("get_text", Effect.READ, "Find texts the game shows to the player, such as the shown name "
                        + "of a unit and its tooltips.")
                        .required("query", Type.STRING, "Name of an object for its shown name, a text key such as "
                                + "TEXT_UNIT_X, or a part of the shown text")
                        .optional("language", Type.STRING, "", "e.g. english. Empty for all.")
                        .does(a -> getText(a.line("query"), a.line("language"))),

                new AgentTool("set_text", Effect.EDIT, "Set a text the game shows to the player, such as the shown name "
                        + "of a unit.")
                        .required("key", Type.STRING, "Name of an object for its shown name, or a text key such as "
                                + "TEXT_UNIT_X")
                        .required("value", Type.STRING, "The text")
                        .required("language", Type.STRING, "e.g. english")
                        .does(a -> setText(a.line("key"), a.text("value"), a.line("language"))),

                new AgentTool("describe_asset", Effect.READ, "What a binary file contains, e.g. the bones, meshes and "
                        + "materials of an ALO model or the size of a texture.")
                        .required("path", Type.STRING, "Path or file name, e.g. Art/Models/Ship.alo")
                        .does(a -> limit(services.describe(any(a.line("path"))))),

                new AgentTool("open_editor", Effect.READ, "Show a file to the user in its editor.")
                        .required("path", Type.STRING, "Path of the file")
                        .optional("line", Type.INTEGER, 1, "Line to show")
                        .does(a -> {
                            File file = any(a.line("path"));
                            workspace.open(file, a.number("line"));
                            return "Opened " + pathOf(file) + ".";
                        }),

                new AgentTool("run_game", Effect.COMMIT, "Start the game with the mod, using a run configuration.")
                        .optional("configuration", Type.STRING, "", "Name of the configuration. Empty for the first one.")
                        .does(a -> runGame(a.line("configuration"))),

                new AgentTool("check_mod", Effect.READ, "Let EAW Advanced load the saved files of the whole mod with the "
                        + "game below it and report missing files, duplicate objects, missing parents and unreadable "
                        + "values. Use check_file for a single file.")
                        .optional("query", Type.STRING, "", "Only lines of the report that contain this text.")
                        .does(a -> checkMod(a.line("query")))
        );
    }

    // ----------
    // Project --
    // ----------

    /**
     * What the user is looking at: the file, the line, the XML object there and the selected text. Without the object a
     * model could not know what "this unit" means.
     */
    public static String situation(Workspace workspace) {
        File file = workspace.current();
        if (file == null) return "";
        String data = Instance.project.data().getPath();
        String path = file.getPath().startsWith(data)
                ? file.getPath().substring(data.length() + 1).replace('\\', '/') : file.getPath();
        StringBuilder b = new StringBuilder("Open in the editor: ").append(path);
        int line = workspace.line();
        if (line > 0) b.append(", cursor in line ").append(line);
        if (path.toLowerCase(Locale.ROOT).endsWith(".xml")) {
            try {
                String text = workspace.read(file);
                List<Element> objects = XmlOutline.of(text).objects();
                Element current = objects.stream().filter(o -> XmlOutline.lineOf(text, o.start()) <= line
                        && line <= XmlOutline.lineOf(text, o.end())).findFirst().orElse(null);
                if (current == null && objects.size() == 1) current = objects.getFirst();
                if (current != null) {
                    b.append("\nObject the user means with \"this\": ").append(current.name())
                            .append(" (").append(current.tag()).append(')');
                } else if (!objects.isEmpty()) {
                    b.append("\nObjects in this file: ").append(String.join(", ",
                            objects.stream().limit(15).map(Element::name).toList()));
                    if (objects.size() > 15) b.append(" and ").append(objects.size() - 15).append(" more");
                }
            } catch (IOException e) {
                // Then without the object
            }
        }
        String selection = workspace.selection();
        if (selection != null && !selection.isBlank()) {
            b.append("\nSelected by the user:\n").append(selection.length() > 3000
                    ? selection.substring(0, 3000) + "..." : selection);
        }
        return b.toString();
    }

    private String projectInfo() throws ToolException {
        Project project = project();
        StringBuilder b = new StringBuilder();
        b.append("Mod: ").append(project.name()).append(" (").append(project.gameType()).append(")\n");
        ResourceIndex resources = Instance.getResources();
        if (resources != null) {
            b.append("Data, later ones override earlier ones: ").append(String.join(" < ",
                    resources.tiers().stream().map(DataTier::name).toList())).append('\n');
        }
        String situation = situation(workspace);
        if (!situation.isEmpty()) b.append(situation).append('\n');
        List<String> unsaved = workspace.openFiles().stream().filter(workspace::unsaved).map(this::pathOf).toList();
        if (!unsaved.isEmpty()) b.append("Unsaved changes: ").append(String.join(", ", unsaved)).append('\n');
        List<String> runs = services.runConfigurations();
        if (!runs.isEmpty()) b.append("Run configurations: ").append(String.join(", ", runs)).append('\n');
        return b.toString().trim();
    }

    private static Project project() throws ToolException {
        if (Instance.project == null) throw new ToolException("No mod is open in the editor.");
        // Names and files are unknown before that
        Instance.whenLoaded().join();
        return Instance.project;
    }

    private String modProblems(String query) throws Exception {
        project();
        String wanted = query.toLowerCase(Locale.ROOT);
        List<String> all = services.modProblems();
        List<String> found = all.stream().filter(l -> l.toLowerCase(Locale.ROOT).contains(wanted)).toList();
        if (all.isEmpty()) return "The mod has no known problems.";
        if (found.isEmpty()) return "None of the %d problems contains '%s'.".formatted(all.size(), query);
        String result = "%d problems:\n".formatted(found.size())
                + String.join("\n", found.subList(0, Math.min(found.size(), 80)));
        return limit(found.size() <= 80 ? result
                : result + "\n... %d more. Use query to filter.".formatted(found.size() - 80));
    }

    private String checkMod(String query) throws Exception {
        List<String> lines = services.checkMod().lines().filter(l -> !l.isBlank() && !l.startsWith("[INFO]")).toList();
        String wanted = query.toLowerCase(Locale.ROOT);
        List<String> found = new ArrayList<>();
        // The report is indented: a heading that matches brings what stands below it
        int below = Integer.MAX_VALUE;
        for (String line : lines) {
            int indent = line.length() - line.stripLeading().length();
            if (indent > below) {
                found.add(line);
            } else if (line.toLowerCase(Locale.ROOT).contains(wanted)) {
                found.add(line);
                below = indent;
            } else {
                below = Integer.MAX_VALUE;
            }
        }
        if (found.isEmpty()) return "The report has no line with '%s'.".formatted(query);
        String result = String.join("\n", found.subList(0, Math.min(found.size(), 80)));
        return found.size() <= 80 ? result
                : result + "\n... %d more lines. Use query to filter.".formatted(found.size() - 80);
    }

    private String runGame(String wanted) throws Exception {
        List<String> names = services.runConfigurations();
        if (names.isEmpty()) throw new ToolException("There is no run configuration. The user has to create one.");
        String name = wanted.isEmpty() ? names.getFirst() : NameMatcher.match(wanted, names).match();
        if (name == null) {
            List<String> containing = names.stream()
                    .filter(n -> n.toLowerCase(Locale.ROOT).contains(wanted.toLowerCase(Locale.ROOT))).toList();
            if (containing.size() == 1) name = containing.getFirst();
        }
        if (name == null) throw new ToolException("No configuration '%s'. Available: %s".formatted(wanted, names));
        return services.launch(name);
    }

    // --------
    // Files --
    // --------

    private String pathOf(File file) {
        ResourceLocation location = ResourceCache.locationOf(file);
        if (location != null) return location.path().substring("Data/".length());
        File data = Instance.project.data();
        if (file.toPath().startsWith(data.toPath())) {
            return data.toPath().relativize(file.toPath()).toString().replace('\\', '/');
        }
        ResourceIndex resources = Instance.getResources();
        if (resources != null) {
            for (DataTier tier : resources.tiers()) {
                if (file.toPath().startsWith(tier.data().toPath())) {
                    return tier.data().toPath().relativize(file.toPath()).toString().replace('\\', '/');
                }
            }
        }
        return file.getPath();
    }

    /** A file of the mod or the game, never one outside of them. */
    File any(String path) throws Exception {
        File file = find(path);
        ResourceCache.ensure(file);
        return file;
    }

    private File find(String path) throws Exception {
        Project project = project();
        String clean = path.replace('\\', '/').replaceFirst("^(\\./|/)+", "");
        String data = project.data().getPath().replace('\\', '/');
        if (path.replace('\\', '/').startsWith(data + "/")) clean = path.replace('\\', '/').substring(data.length() + 1);
        clean = clean.replaceFirst("(?i)^data/", "");
        if (clean.isBlank()) throw new ToolException("The path is empty.");
        if (Arrays.asList(clean.split("/")).contains("..")) throw new ToolException("'..' is not allowed in a path.");

        File own = FileUtil.findSubFile(project.data(), clean);
        if (own.isFile()) return own;
        ResourceIndex resources = Instance.getResources();
        if (resources != null) {
            ResourceLocation location = resources.find("Data/" + clean);
            if (location != null) return ResourceCache.fileOf(location);
            // Often only the file name is given
            String name = clean.substring(clean.lastIndexOf('/') + 1).toLowerCase(Locale.ROOT);
            List<ResourceLocation> same = resources.all().stream()
                    .filter(l -> l.fileName().toLowerCase(Locale.ROOT).equals(name)).toList();
            if (same.size() == 1) return ResourceCache.fileOf(same.getFirst());
            if (same.size() > 1) throw new ToolException("Several files are called %s: %s".formatted(name,
                    String.join(", ", same.stream().limit(8).map(this::shortPath).toList())));
            List<String> close = NameMatcher.search(FilenameUtils.getBaseName(name), resources.all().stream()
                    .filter(l -> l.path().toLowerCase(Locale.ROOT).endsWith(FilenameUtils.getExtension(name)))
                    .map(this::shortPath).toList(), 5);
            if (!close.isEmpty()) {
                throw new ToolException("There is no file '%s'. Similar: %s".formatted(path, String.join(", ", close)));
            }
        }
        throw new ToolException("There is no file '%s'. Use find_files to search for it.".formatted(path));
    }

    private String shortPath(ResourceLocation location) {
        return location.path().substring("Data/".length());
    }

    /** A file that belongs to the mod and may be changed. */
    private File own(String path) throws Exception {
        File file = find(path);
        if (!isOwn(file)) {
            throw new ToolException("%s belongs to the game, not to the mod. Call copy_to_mod with this path first."
                    .formatted(pathOf(file)));
        }
        return file;
    }

    private static boolean isOwn(File file) {
        return file.toPath().normalize().startsWith(Instance.project.data().toPath().normalize());
    }

    private static boolean isText(File file) {
        return TEXT_TYPES.contains(FilenameUtils.getExtension(file.getName()).toLowerCase(Locale.ROOT));
    }

    private static void requireText(File file) throws ToolException {
        if (!isText(file)) {
            throw new ToolException(file.getName() + " is not a text file. Use describe_asset for its content.");
        }
    }

    private String findFiles(String name) throws Exception {
        project();
        ResourceIndex resources = Instance.getResources();
        if (resources == null) throw new ToolException("The files are still being indexed.");
        String wanted = name.replace('\\', '/').toLowerCase(Locale.ROOT).replaceFirst("^data/", "");
        Pattern pattern = Pattern.compile(Arrays.stream(wanted.split("\\*", -1)).map(Pattern::quote)
                .reduce((x, y) -> x + ".*" + y).orElse(""));
        List<ResourceLocation> hits = resources.all().stream()
                .filter(l -> pattern.matcher(shortPath(l).toLowerCase(Locale.ROOT)).find())
                .sorted(java.util.Comparator.comparing((ResourceLocation l) -> !l.tier().editable())
                        .thenComparing(ResourceLocation::path)).toList();
        if (hits.isEmpty()) {
            List<String> close = NameMatcher.search(name, resources.all().stream().map(this::shortPath).toList(), 8);
            return close.isEmpty() ? "No file matches '%s'.".formatted(name)
                    : "No file matches '%s'. Similar:\n%s".formatted(name, String.join("\n", close));
        }
        StringBuilder b = new StringBuilder(hits.size() + " files");
        if (hits.size() > 50) b.append(", the first 50");
        b.append(":\n");
        hits.stream().limit(50).forEach(l -> b.append(shortPath(l)).append(" (").append(l.describe()).append(")\n"));
        return b.toString().trim();
    }

    private String readFile(String path, int from, int count) throws Exception {
        File file = any(path);
        requireText(file);
        String[] lines = workspace.read(file).split("\\R", -1);
        int first = Math.clamp(from, 1, Math.max(1, lines.length));
        int last = Math.min(lines.length, first + Math.clamp(count, 1, 400) - 1);
        StringBuilder b = new StringBuilder("%s, lines %d-%d of %d:\n".formatted(pathOf(file), first, last, lines.length));
        for (int i = first; i <= last; i++) {
            String line = i + ": " + lines[i - 1] + "\n";
            if (b.length() + line.length() > MAX_RESULT) {
                b.append("... continue with line=").append(i);
                break;
            }
            b.append(line);
        }
        return b.toString();
    }

    private String searchText(String query, String path) throws Exception {
        project();
        if (query.isBlank()) throw new ToolException("The query is empty.");
        ResourceIndex resources = Instance.getResources();
        if (resources == null) throw new ToolException("The files are still being indexed.");
        String folder = path.replace('\\', '/').replaceFirst("(?i)^data(/|$)", "").replaceFirst("/+$", "");
        List<ResourceLocation> files = resources.all().stream()
                .filter(l -> TEXT_TYPES.contains(FilenameUtils.getExtension(l.path()).toLowerCase(Locale.ROOT)))
                .filter(l -> folder.isEmpty() || shortPath(l).equalsIgnoreCase(folder)
                        || shortPath(l).toLowerCase(Locale.ROOT).startsWith(folder.toLowerCase(Locale.ROOT) + "/")
                        || l.fileName().equalsIgnoreCase(folder))
                .sorted(java.util.Comparator.comparing((ResourceLocation l) -> !l.tier().editable())
                        .thenComparing(ResourceLocation::path)).toList();
        if (files.isEmpty()) throw new ToolException("There are no text files below '%s'.".formatted(path));

        Pattern pattern = query.strip().matches("[\\w\\s-]+") ? loose(query)
                : Pattern.compile(Pattern.quote(query.strip()), Pattern.CASE_INSENSITIVE);
        record Hits(ResourceLocation file, List<String> lines) {
        }
        Set<File> open = Set.copyOf(workspace.openFiles());
        List<Hits> hits = files.parallelStream().map(l -> {
            try {
                File file = l.isLoose() ? l.file() : null;
                String text = file != null && open.contains(file) ? workspace.read(file) : decode(l.read());
                List<String> lines = new ArrayList<>();
                Matcher m = pattern.matcher(text);
                int line = 1, counted = 0, last = 0;
                while (m.find()) {
                    for (; counted < m.start(); counted++) if (text.charAt(counted) == '\n') line++;
                    if (line == last) continue;
                    last = line;
                    int start = text.lastIndexOf('\n', m.start()) + 1;
                    int end = text.indexOf('\n', m.end());
                    String content = text.substring(start, end < 0 ? text.length() : end).strip();
                    lines.add(shortPath(l) + ":" + line + ": "
                            + (content.length() > 180 ? content.substring(0, 180) + "..." : content));
                }
                return new Hits(l, lines);
            } catch (IOException e) {
                return new Hits(l, List.of());
            }
        }).filter(h -> !h.lines.isEmpty()).toList();

        int total = hits.stream().mapToInt(h -> h.lines.size()).sum();
        if (total == 0) return "'%s' does not occur in %d files.".formatted(query, files.size());
        StringBuilder b = new StringBuilder("%d lines in %d files".formatted(total, hits.size()));
        if (total > 40) b.append(", the first 40");
        b.append(":\n");
        // Show something of every file before one file fills the list
        int perFile = Math.max(3, 40 / hits.size());
        int shown = 0;
        for (Hits h : hits) {
            for (String line : h.lines.subList(0, Math.min(perFile, h.lines.size()))) {
                if (shown++ < 40) b.append(line).append('\n');
            }
        }
        return limit(b.toString().trim());
    }

    private String createFile(String path, String content) throws Exception {
        Project project = project();
        String clean = path.replace('\\', '/').replaceFirst("^(\\./|/)+", "").replaceFirst("(?i)^data/", "");
        if (clean.isBlank() || Arrays.asList(clean.split("/")).contains("..") || clean.contains(":")) {
            throw new ToolException("'%s' is not a path below the mod's Data folder.".formatted(path));
        }
        File file = FileUtil.findSubFile(project.data(), clean);
        requireText(file);
        if (file.exists()) throw new ToolException(pathOf(file) + " exists already. Use edit_file to change it.");
        Files.createDirectories(file.getParentFile().toPath());
        Files.writeString(file.toPath(), content, StandardOpenOption.CREATE_NEW);
        Instance.updateIndexingData(List.of(file));
        workspace.open(file, 1);
        return "Created %s.%s".formatted(pathOf(file), report(file, content, null));
    }

    private String copyToMod(String path) throws Exception {
        File file = find(path);
        if (isOwn(file)) return pathOf(file) + " is already part of the mod.";
        ResourceLocation location = Instance.getResources().find("Data/" + pathOf(file));
        if (location == null) throw new ToolException("Cannot copy " + path);
        File copy = ResourceCache.copyToProject(location, Instance.project.data());
        Instance.updateIndexingData(List.of(copy));
        return "Copied %s from %s. It can be edited now.".formatted(pathOf(copy), location.describe());
    }

    private String editFile(String path, String oldText, String newText) throws Exception {
        File file = own(path);
        requireText(file);
        String text = workspace.read(file);
        if (oldText.isBlank()) throw new ToolException("old_text is empty. Read the file and copy the passage from it.");
        int[] range = locate(text, oldText);
        String before = text.substring(0, range[0]), after = text.substring(range[1]);
        if (range[2] == 1) newText = LINE_NUMBER.matcher(newText).replaceAll("");
        workspace.replace(file, text, range[0], range[1], newText);
        String changed = before + newText + after;
        return "Changed %s at line %d. Not saved yet.%s".formatted(pathOf(file), XmlOutline.lineOf(text, range[0]),
                report(file, changed, text));
    }

    /**
     * Finds the only occurrence of a passage: exactly, or else without regard to spaces and line numbers, which small
     * models often do not copy faithfully.
     *
     * @return start, end, and 1 if line numbers had to be removed
     */
    static int[] locate(String text, String wanted) throws ToolException {
        int first = text.indexOf(wanted);
        if (first >= 0) {
            int second = text.indexOf(wanted, first + 1);
            if (second < 0) return new int[]{first, first + wanted.length(), 0};
            throw new ToolException("old_text occurs several times, for example in lines %d and %d. Include more of the "
                    .formatted(XmlOutline.lineOf(text, first), XmlOutline.lineOf(text, second)) + "surrounding lines.");
        }
        for (int numbers = 0; numbers <= 1; numbers++) {
            String candidate = numbers == 0 ? wanted : LINE_NUMBER.matcher(wanted).replaceAll("");
            if (candidate.isBlank() || numbers == 1 && candidate.equals(wanted)) continue;
            String regex = Arrays.stream(candidate.strip().split("\\s+")).map(Pattern::quote)
                    .reduce((x, y) -> x + "\\s+" + y).orElseThrow();
            Matcher m = Pattern.compile(regex).matcher(text);
            if (m.find()) {
                int start = m.start(), end = m.end();
                if (m.find()) {
                    throw new ToolException("old_text occurs several times. Include more of the surrounding lines.");
                }
                return new int[]{start, end, numbers};
            }
        }
        throw new ToolException("old_text does not occur in the file. Read the file and copy the passage exactly.");
    }

    private String checkFile(String path) throws Exception {
        File file = any(path);
        List<String> problems = services.problems(file, workspace.read(file));
        if (problems.isEmpty()) return "No problems found in " + pathOf(file) + ".";
        return limit("%d problems in %s:\n%s".formatted(problems.size(), pathOf(file), String.join("\n", problems)));
    }

    /** What an edit broke, compared to the text before. */
    private String report(File file, String text, String before) {
        List<String> problems = new ArrayList<>(services.problems(file, text));
        if (before != null && !problems.isEmpty()) {
            // Line numbers move with an edit, so compare without them
            Set<String> old = new LinkedHashSet<>(services.problems(file, before).stream().map(ProjectTools::bare).toList());
            problems.removeIf(p -> old.contains(bare(p)));
        }
        if (problems.isEmpty()) return "";
        return "\nThis caused problems, correct them:\n" + String.join("\n", problems.stream().limit(5).toList());
    }

    private static String bare(String problem) {
        return problem.replaceFirst("^\\D*\\d+\\s*:", "");
    }

    // ----------
    // Objects --
    // ----------

    /** An object together with the document it is in. */
    private record Found(File file, String text, Element element) {
    }

    private String findObject(String name) throws Exception {
        project();
        if (name.toLowerCase(Locale.ROOT).endsWith(".xml")) {
            File file = any(name);
            String text = workspace.read(file);
            List<Element> inFile = XmlOutline.of(text).objects();
            return limit("%d objects in %s:\n%s".formatted(inFile.size(), pathOf(file), String.join("\n", inFile.stream()
                    .map(o -> o.name() + " (" + o.tag() + "), line " + XmlOutline.lineOf(text, o.start())).toList())));
        }
        Map<String, List<IdentifierEntry>> objects = Instance.getIdentifiers().objects();
        List<String> hits = new ArrayList<>();
        String key = name.toLowerCase(Locale.ROOT);
        if (objects.containsKey(name)) hits.add(objects.get(name).getFirst().query());
        for (String hit : NameMatcher.search(name, objects.keySet(), 25)) if (!hits.contains(hit)) hits.add(hit);
        for (String candidate : objects.keySet()) {
            if (hits.size() >= 25) break;
            if (candidate.toLowerCase(Locale.ROOT).contains(key) && !hits.contains(candidate)) hits.add(candidate);
        }
        for (String object : byShownName(name)) if (hits.size() < 30 && !hits.contains(object)) hits.add(object);
        if (hits.isEmpty()) return "No object is called anything like '%s'.".formatted(name);
        StringBuilder b = new StringBuilder("Best matches first:\n");
        for (String hit : hits) {
            IdentifierEntry entry = objects.get(hit).getFirst();
            b.append(hit).append(" - ").append(pathOf(entry.file())).append(", line ").append(entry.line());
            if (!isOwn(entry.file())) b.append(" (game file)");
            b.append('\n');
        }
        return b.append("Use get_object to read the values, such as model, speed or weapons.").toString();
    }

    /** Objects whose shown name contains a text, which is what users know them by. */
    private List<String> byShownName(String name) {
        DATLanguageCollection texts = Instance.getLanguageCollection();
        if (texts == null) return List.of();
        Pattern pattern = loose(name);
        Set<String> keys = new java.util.TreeSet<>(String.CASE_INSENSITIVE_ORDER);
        for (String language : texts.getLanguages()) {
            for (String key : texts.getKeyStrings(language)) {
                String value = texts.getValue(language, key);
                if (value != null && value.length() < 80 && pattern.matcher(value).find()) keys.add(key);
            }
        }
        if (keys.isEmpty() || keys.size() > 200) return List.of();
        List<String> result = new ArrayList<>();
        Pattern textId = Pattern.compile("(?i)<Text_ID>\\s*([\\w.-]+)\\s*</Text_ID>");
        for (ResourceLocation l : Instance.getResources().list("Data/XML", "xml")) {
            try {
                String text = decode(l.read());
                Matcher m = textId.matcher(text);
                XmlOutline outline = null;
                while (m.find() && result.size() < 10) {
                    if (!keys.contains(m.group(1))) continue;
                    if (outline == null) outline = XmlOutline.of(text);
                    int at = m.start();
                    outline.objects().stream().filter(e -> e.start() < at && at < e.end()).findFirst()
                            .ifPresent(e -> result.add(e.name()));
                }
            } catch (IOException e) {
                // Then without this file
            }
        }
        return result.stream().distinct().filter(n -> Instance.getIdentifiers().objects().containsKey(n)).toList();
    }

    /** Finds words whether they are separated by spaces, underscores or hyphens. */
    private static Pattern loose(String text) {
        return Pattern.compile(Arrays.stream(text.strip().split("[\\s_-]+")).filter(w -> !w.isEmpty()).map(Pattern::quote)
                .reduce((x, y) -> x + "[\\s_-]*" + y).orElse("(?!)"), Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);
    }

    private Found object(String name) throws Exception {
        project();
        // Objects in unsaved documents are not in the index yet
        for (File file : workspace.openFiles()) {
            if (!file.getName().toLowerCase(Locale.ROOT).endsWith(".xml") || !isOwn(file)) continue;
            String text = workspace.read(file);
            Element element = XmlOutline.of(text).object(name);
            if (element != null) return new Found(file, text, element);
        }
        Map<String, List<IdentifierEntry>> objects = Instance.getIdentifiers().objects();
        NameMatcher.Result result = NameMatcher.match(name, objects.keySet());
        if (result.match() == null) {
            throw new ToolException(result.suggestions().isEmpty()
                    ? "There is no object '%s'. Use find_object to search for it.".formatted(name)
                    : "There is no object '%s'. Did you mean: %s?".formatted(name, String.join(", ", result.suggestions())));
        }
        for (IdentifierEntry entry : objects.get(result.match())) {
            String text = workspace.read(entry.file());
            Element element = XmlOutline.of(text).object(result.match());
            if (element != null) return new Found(entry.file(), text, element);
        }
        throw new ToolException("'%s' is not an object of its own in its file. Use search_text.".formatted(result.match()));
    }

    private static final String VARIANT = "Variant_Of_Existing_Type";

    private String getObject(String name, String tags) throws Exception {
        Found found = object(name);
        Element object = found.element;
        StringBuilder b = new StringBuilder("%s %s in %s, line %d%s\n".formatted(object.tag(), object.name(),
                pathOf(found.file), XmlOutline.lineOf(found.text, object.start()),
                isOwn(found.file) ? "" : " (game file, use copy_to_mod before changing it)"));
        if (tags.isBlank()) {
            for (Element tag : object.children()) {
                if (tag.children().isEmpty()) {
                    b.append(tag.tag()).append(": ").append(withText(shorten(tag.value(found.text)))).append('\n');
                } else {
                    b.append(tag.tag()).append(": {");
                    tag.children().stream().limit(30).forEach(c -> b.append(c.tag()).append(": ")
                            .append(shorten(c.value(found.text))).append("; "));
                    b.append("}\n");
                }
            }
            List<Element> variant = object.childrenNamed(VARIANT);
            if (!variant.isEmpty()) {
                b.append("All other tags are inherited from ").append(variant.getFirst().value(found.text)).append(".\n");
            }
            return limit(b.toString().trim());
        }
        for (String tag : tags.split("[,;\\s]+")) {
            if (!tag.isBlank()) b.append(tag).append(": ").append(withText(tagValue(found, tag))).append('\n');
        }
        return limit(b.toString().trim());
    }

    /** Adds what the player sees to a text key. */
    // ----------
    // Balance --
    // ----------

    /** Shown with the calculated values, as far as a unit has them. */
    private static final List<String> BALANCE = List.of("Shield_Points", "Shield_Refresh_Rate", "Energy_Capacity",
            "Max_Speed", "Armor_Type", "Shield_Armor_Type", "Build_Cost_Credits", "Tactical_Build_Cost_Multiplayer",
            "Population_Value", "AI_Combat_Power");

    private String unitStats(String names, int seconds, String armor, String shield) throws Exception {
        project();
        List<String> units = Arrays.stream(names.split("[,;]")).map(String::strip).filter(s -> !s.isEmpty())
                .distinct().toList();
        if (units.isEmpty()) throw new ToolException("Give the name of a unit.");
        if (units.size() > 20) throw new ToolException("At most 20 units at once.");
        if (seconds < 1 || seconds > 3600) throw new ToolException("seconds must be from 1 to 3600.");
        // Small models fill in the word itself, and mean any target
        if (armor.isBlank() || armor.matches("(?i)armou?r|hull|any|default|none")) armor = Damage.DEFAULT_ARMOR;
        if (shield.isBlank() || shield.matches("(?i)shields?|any|default|none")) shield = Damage.DEFAULT_SHIELD;
        Set<String> types = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
        DATypeData.getAllMods().forEach(m -> types.add(m.getArmor()));
        for (String type : List.of(armor, shield)) {
            boolean standard = type.equalsIgnoreCase(Damage.DEFAULT_ARMOR) || type.equalsIgnoreCase(Damage.DEFAULT_SHIELD);
            if (!standard && !types.contains(type)) {
                throw new ToolException("There are no damage factors for '%s'. Known: %s".formatted(type,
                        String.join(", ", types)));
            }
        }
        UnitEditorSettings settings = UnitEditorSettings.forCalculation(seconds, armor, shield);
        StringBuilder b = new StringBuilder("Damage in %d seconds against %s and %s, if every shot hits.\n"
                .formatted(seconds, armor, shield));
        for (String name : units) b.append('\n').append(statsOf(name, settings, units.size() == 1)).append('\n');
        return limit(b.toString().strip());
    }

    private String statsOf(String name, UnitEditorSettings settings, boolean detailed) throws Exception {
        Found unit = object(name);
        UnitSummary.Values values = valuesOf(unit);
        List<UnitSummary.Values> hardpoints = new ArrayList<>();
        List<String> lines = new ArrayList<>(), missing = new ArrayList<>();
        for (String hardpoint : values.text("HardPoints").split("[,\\s]+")) {
            if (hardpoint.isBlank()) continue;
            UnitSummary.Values found;
            try {
                found = valuesOf(exactly(hardpoint));
            } catch (ToolException e) {
                missing.add(hardpoint);
                continue;
            }
            hardpoints.add(found);
            UnitSummary one = UnitSummary.of(found, List.of(found), 0, this::projectile, settings);
            if (detailed && one.weapons() > 0) {
                lines.add("  %s: %s, hull %.0f, shield %.0f".formatted(hardpoint, found.text("Fire_Projectile_Type"),
                        one.hull(), one.shield()));
            }
        }
        UnitSummary own = UnitSummary.of(values, List.of(), 0, this::projectile, settings);
        if (detailed && own.ownWeapon()) {
            lines.add("  weapon of the unit itself: %s, hull %.0f, shield %.0f".formatted(
                    String.join(", ", UnitSummary.ownProjectiles(values)), own.hull(), own.shield()));
        }
        UnitSummary sum = UnitSummary.of(values, hardpoints, UnitSummary.abilityDamage(unit.text, unit.element),
                this::projectile, settings);
        double seconds = sum.seconds();
        StringBuilder b = new StringBuilder(unit.element.name());
        b.append("\nHealth: %.0f, hardpoints: %d, weapons: %d".formatted(sum.health(), sum.hardpoints(),
                sum.weapons() + (sum.ownWeapon() ? 1 : 0)));
        if (sum.ownWeapon()) b.append(sum.weapons() == 0 ? " (of the unit itself)" : " (one of the unit itself)");
        List<String> members = membersOf(unit, values);
        if (!members.isEmpty()) {
            b.append("\nThis is a group of: ").append(String.join(", ", members))
                    .append(". Call unit_stats for these units to get the damage.");
        } else if (sum.weapons() == 0 && !sum.ownWeapon() && sum.hull() == 0 && sum.shield() == 0) {
            b.append("\nDamage: none. It has no weapon.");
        } else {
            b.append("\nHull damage: %.0f (%.1f per second), shield damage: %.0f (%.1f per second), energy damage: %.0f"
                    .formatted(sum.hull(), sum.hull() / seconds, sum.shield(), sum.shield() / seconds, sum.energy()));
        }
        List<String> others = BALANCE.stream().filter(t -> !values.text(t).isBlank())
                .map(t -> t + ": " + values.text(t)).toList();
        if (!others.isEmpty()) b.append('\n').append(String.join(", ", others));
        lines.forEach(line -> b.append('\n').append(line));
        if (!missing.isEmpty()) b.append("\nNot found: ").append(String.join(", ", missing));
        return b.toString();
    }

    /** The units of a squadron or company. */
    private static List<String> membersOf(Found group, UnitSummary.Values values) {
        for (String tag : List.of("Squadron_Units", "Company_Units")) {
            // Every line adds units
            String own = String.join(",", group.element.childrenNamed(tag).stream().map(e -> e.value(group.text)).toList());
            List<String> units = XmlEdits.items(own.isBlank() ? values.text(tag) : own);
            if (!units.isEmpty()) return units.stream().distinct().toList();
        }
        return List.of();
    }

    /** Like {@link #object}, but the game does not guess either. */
    private Found exactly(String name) throws Exception {
        Found found = object(name);
        if (!found.element.name().equalsIgnoreCase(name)) throw new ToolException("There is no object '" + name + "'.");
        return found;
    }

    private UnitSummary.Values valuesOf(Found found) {
        return UnitSummary.Values.of(found.text, found.element,
                Inheritance.of(found.text, found.element, this::sourceOf));
    }

    private Inheritance.Source sourceOf(String name) {
        try {
            Found found = exactly(name);
            return new Inheritance.Source(found.text, found.element);
        } catch (Exception e) {
            return null;
        }
    }

    private UnitSummary.Values projectile(String name) {
        try {
            return valuesOf(exactly(name));
        } catch (Exception e) {
            return null;
        }
    }

    private static String withText(String value) {
        String text = shown(value);
        return text == null ? value : value + " (shown as \"" + shorten(text) + "\", change it with set_text)";
    }

    /** The value of a tag, which may come from the object this one is a variant of. */
    private String tagValue(Found found, String tag) throws Exception {
        Found current = found;
        for (int depth = 0; depth < 8; depth++) {
            List<Element> hits = current.element.childrenNamed(tag);
            if (!hits.isEmpty()) {
                String text = current.text;
                String value = String.join(" | ", hits.stream().map(h -> h.value(text)).toList());
                return depth == 0 ? value : value + " (inherited from " + current.element.name() + ")";
            }
            List<Element> variant = current.element.childrenNamed(VARIANT);
            if (variant.isEmpty()) break;
            try {
                current = object(variant.getFirst().value(current.text));
            } catch (ToolException e) {
                break;
            }
        }
        List<String> names = found.element.children().stream().map(Element::tag).distinct().toList();
        List<String> close = NameMatcher.search(tag, names, 3);
        String text = found.text;
        if (close.isEmpty() && tag.toLowerCase(Locale.ROOT).matches(".*(weapon|damage|dps|firepower).*")) {
            return "(not set) Weapons are in the hardpoints of a unit or in its Projectile_Types. Call unit_stats for its damage.";
        }
        return "(not set)" + (close.isEmpty() ? "" : " similar tags: " + String.join(", ", close.stream()
                .map(t -> t + " = " + shorten(found.element.childrenNamed(t).getFirst().value(text))).toList()));
    }

    private String setTag(String name, String tag, String value, boolean remove) throws Exception {
        tag = tag.replaceAll("[<>/\\s]", "");
        if (!tag.matches("[A-Za-z_][\\w.-]*")) throw new ToolException("'%s' is not a tag name.".formatted(tag));
        if (tag.equalsIgnoreCase("Name")) {
            throw new ToolException("Name is not a tag. To change the name players see, call set_text with key=%s. "
                    .formatted(name) + "To change the name in the files, use edit_file.");
        }
        Found found = object(name);
        Element object = found.element;
        if (!isOwn(found.file)) {
            throw new ToolException("%s is defined in the game's file %s. Call copy_to_mod with this path first."
                    .formatted(object.name(), pathOf(found.file)));
        }
        String text = found.text;
        List<Element> hits = object.childrenNamed(tag);
        String note = "";
        if (!remove) {
            // The value may be inherited
            String current = tagValue(found, tag).replaceFirst(" \\(inherited.*", "");
            value = relative(value, current);
            note = implausible(current, value);
        }
        if (hits.size() > 1) {
            throw new ToolException("%s has %d %s tags, in lines %s. Use edit_file for the right one.".formatted(
                    object.name(), hits.size(), tag, String.join(", ", hits.stream()
                            .map(h -> String.valueOf(XmlOutline.lineOf(text, h.start()))).toList())));
        }
        int start, end;
        String replacement, old;
        if (hits.isEmpty()) {
            if (remove) throw new ToolException("%s has no tag %s.".formatted(object.name(), tag));
            requireKnown(tag, object.tag());
            if (object.selfClosing(text)) throw new ToolException("The object is empty. Use edit_file.");
            old = null;
            String newline = "\n";
            String indent = object.children().isEmpty() ? "\t\t"
                    : indentOf(text, object.children().getFirst().start());
            // After the last tag, before the object's end tag and its indentation
            int at = object.children().isEmpty() ? object.contentStart() : object.children().getLast().end();
            start = at;
            end = at;
            replacement = newline + indent + "<" + tag + ">" + escape(value) + "</" + tag + ">";
        } else {
            Element hit = hits.getFirst();
            old = hit.value(text);
            if (remove) {
                start = hit.start();
                end = hit.end();
                // Take the whole line if nothing else is on it
                int lineStart = text.lastIndexOf('\n', start - 1) + 1;
                int lineEnd = text.indexOf('\n', end);
                if (lineEnd >= 0 && text.substring(lineStart, start).isBlank() && text.substring(end, lineEnd).isBlank()) {
                    start = lineStart;
                    end = lineEnd + 1;
                }
                replacement = "";
            } else if (hit.selfClosing(text)) {
                start = hit.start();
                end = hit.end();
                replacement = "<" + hit.tag() + ">" + escape(value) + "</" + hit.tag() + ">";
            } else {
                String content = hit.content(text);
                if (content.contains("<")) {
                    throw new ToolException("%s contains comments or other tags. Use edit_file at line %d.".formatted(
                            tag, XmlOutline.lineOf(text, hit.start())));
                }
                int lead = content.length() - content.stripLeading().length();
                start = hit.contentStart() + (content.isBlank() ? 0 : lead);
                end = hit.contentStart() + (content.isBlank() ? content.length() : content.stripTrailing().length());
                replacement = escape(value);
            }
        }
        workspace.replace(found.file, text, start, end, replacement);
        String changed = text.substring(0, start) + replacement + text.substring(end);
        String what = remove ? "Removed %s from %s (it was: %s)".formatted(tag, object.name(), old)
                : old == null ? "Added %s = %s to %s".formatted(tag, value, object.name())
                : "Changed %s of %s from %s to %s".formatted(tag, object.name(), old.isEmpty() ? "(empty)" : old, value);
        return "%s in %s, line %d. Not saved yet.%s".formatted(what, pathOf(found.file),
                XmlOutline.lineOf(changed, Math.min(changed.length(), old == null ? start + 2 : start)),
                note + report(found.file, changed, text));
    }

    private static final Pattern RELATIVE = Pattern.compile("([*/])\\s*(\\d*\\.?\\d+)|([+-])\\s*(\\d*\\.?\\d+)\\s*%");

    /** Small models are bad at arithmetic, so they can leave it to the editor. */
    static String relative(String value, String current) throws ToolException {
        Matcher m = RELATIVE.matcher(value.strip());
        if (!m.matches()) return value;
        java.math.BigDecimal old;
        try {
            old = new java.math.BigDecimal(current.strip().replaceFirst("(?i)f$", ""));
        } catch (NumberFormatException e) {
            throw new ToolException("The current value '%s' is no number, so give the new value itself.".formatted(current));
        }
        java.math.BigDecimal factor = new java.math.BigDecimal(m.group(1) != null ? m.group(2) : m.group(4));
        java.math.MathContext precision = new java.math.MathContext(7);
        java.math.BigDecimal result;
        if (m.group(1) == null) {
            java.math.BigDecimal part = old.multiply(factor).divide(java.math.BigDecimal.valueOf(100), precision);
            result = m.group(3).equals("+") ? old.add(part) : old.subtract(part);
        } else if (m.group(1).equals("*")) {
            result = old.multiply(factor);
        } else {
            if (factor.signum() == 0) throw new ToolException("Cannot divide by zero.");
            result = old.divide(factor, precision);
        }
        result = result.round(precision).stripTrailingZeros();
        // The file's own way of writing: 600 stays a whole number, 300.0 keeps its decimal
        if (current.contains(".") && result.scale() <= 0) result = result.setScale(1);
        return result.toPlainString();
    }

    private static String implausible(String current, String value) {
        try {
            double factor = Double.parseDouble(value) / Double.parseDouble(current);
            if (factor > 20 || factor > 0 && factor < 0.05) {
                return "\nNote: that is %.4g times the old value. Correct it if this is not what the user wants."
                        .formatted(factor);
            }
        } catch (NumberFormatException e) {
            // Not a number, nothing to compare
        }
        return "";
    }

    /** Adding a tag that no object has and no documentation knows is a mistake of the model. */
    private void requireKnown(String tag, String type) throws ToolException {
        if (services.isKnownTag(tag, type)) return;
        List<String> close = NameMatcher.search(tag, services.knownTags(type), 5);
        throw new ToolException("The game knows no tag %s for %s.%s".formatted(tag, type,
                close.isEmpty() ? " Use lookup_docs to find the right one."
                        : " Similar: " + String.join(", ", close)));
    }

    private String copyObject(String source, String newName, String path) throws Exception {
        if (!newName.matches("[\\w.-]+")) {
            throw new ToolException("A name may only contain letters, digits, _, - and dots.");
        }
        if (Instance.getIdentifiers().objects().containsKey(newName)) {
            throw new ToolException("There is already an object called %s.".formatted(newName));
        }
        Found found = object(source);
        File target = path.isBlank() ? found.file : own(path);
        if (!isOwn(target)) {
            throw new ToolException("%s belongs to the game. Name a file of the mod in 'path', or call copy_to_mod first."
                    .formatted(pathOf(target)));
        }
        Element object = found.element;
        String copy = found.text.substring(object.start(), object.end());
        Matcher m = Pattern.compile("(?i)(\\sname\\s*=\\s*[\"'])[^\"']*").matcher(copy);
        if (!m.find()) throw new ToolException("The object has no Name attribute.");
        copy = copy.substring(0, m.end(1)) + newName + copy.substring(m.end());

        String text = workspace.read(target);
        String newline = "\n";
        int at;
        if (target.equals(found.file)) {
            at = object.end();
        } else {
            Element root = XmlOutline.of(text).root();
            if (root == null || root.selfClosing(text)) throw new ToolException(pathOf(target) + " has no root element.");
            at = root.children().isEmpty() ? root.contentStart() : root.children().getLast().end();
        }
        String inserted = newline + newline + indentOf(found.text, object.start()) + copy;
        workspace.replace(target, text, at, at, inserted);
        return "Created %s as a copy of %s in %s, line %d. Not saved yet. Change its values with set_tag.".formatted(
                newName, object.name(), pathOf(target), XmlOutline.lineOf(text, at) + 2);
    }

    private static String indentOf(String text, int offset) {
        String before = text.substring(text.lastIndexOf('\n', Math.max(0, offset - 1)) + 1, offset);
        return before.isBlank() ? before : "\t";
    }

    private static String escape(String value) {
        // Only what is not escaped already
        return value.replaceAll("&(?!(amp|lt|gt|quot|apos|#\\w+);)", "&amp;").replace("<", "&lt;");
    }

    // --------
    // Texts --
    // --------

    private static DATLanguageCollection texts() throws ToolException {
        project();
        DATLanguageCollection texts = Instance.getLanguageCollection();
        if (texts == null || texts.getLanguages().length == 0) {
            throw new ToolException("The mod has no text files (Text/MasterTextFile_*.dat).");
        }
        return texts;
    }

    /** The key of the shown name if this is an object, otherwise the text itself. */
    private String textKey(DATLanguageCollection texts, String wanted) {
        String key = wanted.trim();
        for (String language : texts.getLanguages()) {
            for (String known : texts.getKeyStrings(language)) if (known.equalsIgnoreCase(key)) return known;
        }
        try {
            String id = tagValue(object(key), "Text_ID").replaceFirst(" \\(inherited.*", "");
            return id.startsWith("(") ? key : id;
        } catch (Exception e) {
            return key;
        }
    }

    /** The text of a key in English or else the first language there is. */
    private static String shown(String key) {
        DATLanguageCollection texts = Instance.getLanguageCollection();
        if (texts == null || !key.regionMatches(true, 0, "TEXT_", 0, 5) || key.contains(" ")) return null;
        List<String> languages = new ArrayList<>(List.of(texts.getLanguages()));
        languages.sort(java.util.Comparator.comparing(l -> !l.equals("english")));
        for (String language : languages) {
            String text = texts.getValue(language, key);
            if (text == null) text = texts.getValue(language, key.toUpperCase(Locale.ROOT));
            if (text != null && !text.isBlank()) return text;
        }
        return null;
    }

    private String getText(String query, String language) throws Exception {
        DATLanguageCollection texts = texts();
        query = textKey(texts, query);
        Collection<String> languages = language.isBlank() ? List.of(texts.getLanguages())
                : List.of(language(texts, language));
        StringBuilder b = new StringBuilder();
        int count = 0;
        String wanted = query.toLowerCase(Locale.ROOT);
        for (String lang : languages) {
            for (boolean exact : new boolean[]{true, false}) {
                for (String key : texts.getKeyStrings(lang)) {
                    String value = texts.getValue(lang, key);
                    boolean same = key.equalsIgnoreCase(query);
                    boolean hit = exact ? same : !same && (key.toLowerCase(Locale.ROOT).contains(wanted)
                            || value != null && value.toLowerCase(Locale.ROOT).contains(wanted));
                    if (hit && ++count <= 25) {
                        b.append(key).append(" (").append(lang).append("): ").append(shorten(value)).append('\n');
                    }
                }
            }
        }
        if (count == 0) return "No text matches '%s'.".formatted(query);
        if (count > 25) b.append("... and ").append(count - 25).append(" more");
        return limit(b.toString().trim());
    }

    private String setText(String key, String value, String language) throws Exception {
        DATLanguageCollection texts = texts();
        key = textKey(texts, key);
        if (!key.matches("[\\w.-]+")) throw new ToolException("'%s' is not a text key.".formatted(key));
        String lang = language(texts, language);
        DATFile file = texts.getDAT(lang);
        String existing = Arrays.stream(texts.getKeyStrings(lang)).filter(key::equalsIgnoreCase).findFirst().orElse(null);
        String old = existing == null ? null : texts.getValue(lang, existing);
        if (existing != null) file.editValue(existing, value);
        else texts.addEntry(key.toUpperCase(Locale.ROOT), value, lang);
        workspace.textChanged(lang, existing != null ? existing : key.toUpperCase(Locale.ROOT));
        return existing == null
                ? "Added %s for %s. The other languages got a TODO entry. Not saved yet.".formatted(key, lang)
                : "Changed %s for %s from '%s' to '%s'. Not saved yet.".formatted(existing, lang, shorten(old), value);
    }

    private static String language(DATLanguageCollection texts, String wanted) throws ToolException {
        String key = switch (wanted.toLowerCase(Locale.ROOT)) {
            case "en", "englisch" -> "english";
            case "de", "deutsch" -> "german";
            case "fr" -> "french";
            case "es" -> "spanish";
            case "it" -> "italian";
            default -> wanted.toLowerCase(Locale.ROOT);
        };
        for (String language : texts.getLanguages()) if (language.equalsIgnoreCase(key)) return language;
        throw new ToolException("The mod has no texts for '%s', only: %s".formatted(wanted,
                String.join(", ", texts.getLanguages())));
    }

    // ---------
    // Helper --
    // ---------

    private static String shorten(String value) {
        if (value == null) return "";
        return value.length() > 400 ? value.substring(0, 400) + "... (" + value.length() + " characters)" : value;
    }

    private static String limit(String text) {
        return text.length() <= MAX_RESULT ? text
                : text.substring(0, MAX_RESULT) + "\n... shortened, ask for something more specific";
    }

    /** The text of a file with LF as line end, as the editors show it. */
    public static String decode(byte[] bytes) {
        return TextFile.of(bytes).text();
    }
}
