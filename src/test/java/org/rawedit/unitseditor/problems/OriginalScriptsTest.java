package org.rawedit.unitseditor.problems;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.rawedit.unitseditor.parser.EaWLuaParser;
import org.rawedit.unitseditor.parser.ParsingException;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertTrue;

/** The published scripts of the game show whether correct Lua is taken for a mistake. */
@EnabledIfEnvironmentVariable(named = "EAW_GAME_DATA", matches = ".+")
class OriginalScriptsTest {

    @Test
    void originalScriptsHaveAlmostNoMistakes() throws Exception {
        Map<String, String> errors = new ConcurrentHashMap<>();
        int files = 0;
        for (String game : List.of("Base", "FoC")) {
            Path folder = Path.of(System.getenv("EAW_GAME_DATA"), game, "Data");
            List<Path> scripts;
            try (Stream<Path> walk = Files.walk(folder)) {
                scripts = walk.filter(p -> p.toString().toLowerCase().endsWith(".lua")).toList();
            }
            files += scripts.size();
            scripts.parallelStream().forEach(script -> {
                try {
                    byte[] bytes = Files.readAllBytes(script);
                    if (bytes.length > 0 && bytes[0] == 0x1B) return;
                    new EaWLuaParser().parse(new String(bytes, StandardCharsets.ISO_8859_1));
                } catch (ParsingException e) {
                    errors.put(folder.relativize(script).toString(), e.getLine() + ": " + e.getMessage());
                } catch (java.io.IOException e) {
                    errors.put(script.toString(), e.toString());
                }
            });
        }
        System.out.println("LUA " + errors.size() + " of " + files + " scripts: " + errors);
        assertTrue(files > 100);
        assertTrue(errors.size() <= files / 100, errors.toString());
    }
}
