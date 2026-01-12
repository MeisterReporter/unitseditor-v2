package org.rawedit.unitseditor.editor;

import org.rawedit.unitseditor.data.DefinitionLocation;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Queue;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Utility to resolve all origins (definitions) of a Lua identifier.
 * <p>
 * Search strategy:
 * - BFS starting from startFile: scan each visited file for occurrences (local/global assignments and function declarations)
 * - enqueue files referenced by top-level require(...) statements (module names -> file paths)
 * - avoid cycles by tracking visited absolute paths
 * <p>
 * Returns a list of DefinitionLocation (may be empty).
 */
public final class LuaResolver {

    private static final Pattern REQUIRE_PATTERN = Pattern.compile(
            "require\\s*\\(?\\s*['\"]([A-Za-z0-9_./\\\\-]+)['\"]\\s*\\)?");
    private static final Pattern IDENT_PATTERN = Pattern.compile("[A-Za-z_][A-Za-z0-9_\\.]*");

    private LuaResolver() { /* static utility */ }

    /**
     * Resolve all definition locations for the given identifier name starting from startFile
     * and searching recursively through required modules (relative to startFile and projectRoot).
     *
     * @param name        identifier name to search for
     * @param startFile   file where search begins (may be null)
     * @param projectRoot project root to resolve module paths (may be null)
     * @return list of found DefinitionLocation (empty if none)
     */
    public static List<DefinitionLocation> resolveSymbol(String name, File startFile, File projectRoot) {
        if (name == null || name.isEmpty() || startFile == null) return Collections.emptyList();

        List<DefinitionLocation> results = new ArrayList<>();
        try {
            Set<Path> visited = new HashSet<>();
            Queue<File> q = new ArrayDeque<>();
            q.add(startFile);

            while (!q.isEmpty()) {
                File f = q.poll();
                if (f == null || !f.exists() || !f.isFile()) continue;
                Path p = f.toPath().toAbsolutePath().normalize();
                if (!visited.add(p)) continue;

                String text = readFileSafe(p);
                // collect definitions in current file
                results.addAll(findDefinitionsInText(name, text, f));

                // collect requires and enqueue their resolved files
                for (String mod : findRequires(text)) {
                    File resolved = resolveModuleToFile(mod, projectRoot);
                    if (resolved != null && resolved.exists() && resolved.isFile()) q.add(resolved);
                }
            }
        } catch (Exception ignored) {
        }
        return results;
    }

    /**
     * Versucht, das gegebene Lua-Modul (z.\ B. "foo.bar" oder "path/to/file") aufzulösen.
     * Validiert den Modul‑String und verhindert Pfadtraversal / absolute Pfade.
     *
     * @param module      module string aus require(...) (ohne quotes)
     * @param projectRoot project root (kann null sein)
     * @return Optional mit existierender Datei, sonst Optional.empty()
     */
    public static Optional<File> findModule(String module, File projectRoot) {
        File found = resolveModuleToFile(module, projectRoot);
        return Optional.ofNullable(found);
    }

    private static String readFileSafe(Path p) {
        try {
            return Files.readString(p, StandardCharsets.UTF_8);
        } catch (IOException e) {
            try {
                return Files.readString(p);
            } catch (Exception ex) {
                return "";
            }
        }
    }

    /**
     * Find all occurrences of definitions for the given identifier in the provided text.
     * Looks for:
     * - local function NAME
     * - function [module.]NAME(
     * - local NAME (var)
     * - ^\s*NAME\s*=
     * <p>
     * Note: For plain global assignments (^\s*NAME\s*=) only the first occurrence in the file
     * is considered the definition; subsequent assignments are treated as reassignments and ignored here.
     */
    private static List<DefinitionLocation> findDefinitionsInText(String name, String text, File file) {
        List<DefinitionLocation> out = new ArrayList<>();
        if (text == null) text = "";

        // Patterns tailored to this identifier (use word boundaries where appropriate)
        Pattern localFunc = Pattern.compile("\\blocal\\s+function\\s+" + Pattern.quote(name) + "\\b");
        // Matches:
        // - function NAME(
        // - function class.NAME(
        // - function class:NAME(
        Pattern func = Pattern.compile("\\bfunction\\s+(?:[A-Za-z_][A-Za-z0-9_.]*[.:])?" + Pattern.quote(name) + "\\s*\\(");
        Pattern localVar = Pattern.compile("\\blocal\\s+" + Pattern.quote(name) + "\\b\\s*(?:=|,|$)");
        Pattern globalAssign = Pattern.compile("(?m)^\\s*" + Pattern.quote(name) + "\\s*=");

        Matcher m;

        // local function definitions - include all
        m = localFunc.matcher(text);
        while (m.find()) out.add(toLocation(file, text, m.start(), m.end()));

        // function declarations (possibly module-prefixed) - include all
        m = func.matcher(text);
        while (m.find()) out.add(toLocation(file, text, m.start(), m.end()));

        // local variable declarations - include all
        m = localVar.matcher(text);
        while (m.find()) out.add(toLocation(file, text, m.start(), m.end()));

        // global assignments: only consider the first (earliest) occurrence in the file as definition
        m = globalAssign.matcher(text);
        int firstGlobalStart = Integer.MAX_VALUE;
        int firstGlobalEnd = -1;
        while (m.find()) {
            if (m.start() < firstGlobalStart) {
                firstGlobalStart = m.start();
                firstGlobalEnd = m.end();
            }
        }
        if (firstGlobalEnd >= 0 && firstGlobalStart < Integer.MAX_VALUE) {
            out.add(toLocation(file, text, firstGlobalStart, firstGlobalEnd));
        }

        return out;
    }

    private static DefinitionLocation toLocation(File file, String text, int start, int end) {
        int line = 1;
        int col = 1;
        int limit = Math.max(0, Math.min(start, text.length()));
        for (int i = 0; i < limit; i++) {
            if (text.charAt(i) == '\n') {
                line++;
                col = 1;
            } else {
                col++;
            }
        }
        return new DefinitionLocation(file, line, col, start, end);
    }

    private static List<String> findRequires(String text) {
        List<String> out = new ArrayList<>();
        Matcher m = REQUIRE_PATTERN.matcher(text);
        while (m.find()) {
            String mod = m.group(1);
            if (mod != null && !mod.isBlank()) out.add(mod);
        }
        return out;
    }

    // java
    private static File resolveModuleToFile(String module, File projectDir) {
        if (module == null || module.isBlank()) return null;

        // use forward slashes for checks
        String mod = module.replace('\\', '/').trim();
        // reject obvious dangerous inputs: path traversal, absolute paths, unsafe characters
        if (mod.contains("..")) return null;
        if (mod.startsWith("/") || mod.startsWith("\\")) return null;
        if (mod.matches("^[A-Za-z]:.*")) return null;
        // allow only safe characters (letters, digits, underscore, dot, slash, hyphen)
        if (!mod.matches("[A-Za-z0-9_./\\-]+")) return null;

        List<File> dirsToSearch = listDirectoriesRecursively(projectDir);

        String[] dotSegments = mod.replace('/', '.').split("\\.");
        for (File base : dirsToSearch) {
            File found = findCaseInsensitivePath(base, dotSegments);
            if (found != null) {
                try {
                    Path realFound = found.toPath().toRealPath().normalize();
                    try {
                        Path realBase = projectDir.toPath().toRealPath().normalize();
                        if (realFound.startsWith(realBase)) return realFound.toFile();
                    } catch (IOException ignored) { /* skip */ }
                } catch (IOException ignored) { /* skip */ }
            }
        }

        return null;
    }

    private static File findCaseInsensitivePath(File baseDir, String[] segments) {
        if (baseDir == null || segments == null || segments.length == 0) return null;
        File current = baseDir;
        for (int i = 0; i < segments.length; i++) {
            String seg = segments[i];
            boolean last = (i == segments.length - 1);
            File[] children = current.listFiles();
            if (children == null) return null;
            File match = null;
            for (File ch : children) {
                String name = ch.getName();
                if (last) {
                    // last segment may map to "name.lua" or a file named exactly
                    if (name.equalsIgnoreCase(seg) || name.equalsIgnoreCase(seg + ".lua")) {
                        if (ch.isFile()) {
                            match = ch;
                            break;
                        }
                    }
                } else {
                    if (ch.isDirectory() && name.equalsIgnoreCase(seg)) {
                        match = ch;
                        break;
                    }
                }
            }
            if (match == null) return null;
            current = match;
        }
        return (current.exists() && current.isFile()) ? current : null;
    }

    private static List<File> listDirectoriesRecursively(File root) {
        List<File> dirs = new ArrayList<>();
        if (root == null || !root.exists() || !root.isDirectory()) return dirs;

        Queue<File> q = new ArrayDeque<>();
        q.add(root);

        while (!q.isEmpty()) {
            File current = q.poll();
            if (current == null || !current.exists() || !current.isDirectory()) continue;
            dirs.add(current);

            File[] children = current.listFiles();
            if (children != null) {
                for (File child : children) {
                    if (child.isDirectory()) {
                        q.add(child);
                    }
                }
            }
        }

        return dirs;
    }
}
