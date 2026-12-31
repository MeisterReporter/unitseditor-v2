package org.rawedit.unitseditor.docs;

import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Measures how often the validator complains about the published files of the game.
 */
class TagValidatorGameDataTest {

    @Test
    void empireAtWarGivesAlmostNoFindings() throws Exception {
        assertAlmostNoFindings("Base");
    }

    @Test
    void forcesOfCorruptionGivesAlmostNoFindings() throws Exception {
        assertAlmostNoFindings("FoC");
    }

    private static void assertAlmostNoFindings(String edition) throws Exception {
        TagValidator validator = new TagValidator(TagValidator.Target.ORIGINAL);
        int[] elements = {0};
        int findings = 0;
        Map<TagValidator.Problem, Integer> byProblem = new TreeMap<>();
        Map<String, Integer> details = new TreeMap<>();
        long time = System.nanoTime();
        List<Path> files = GameData.files(edition, "XML", ".xml");
        for (Path file : files) {
            String text = GameData.read(file);
            XmlScanner.scan(text, e -> elements[0]++);
            for (TagValidator.Finding f : validator.validate(text)) {
                findings++;
                byProblem.merge(f.problem(), 1, Integer::sum);
                details.merge("%s %s@%s = %s (%s) %s".formatted(f.problem(), f.tag(), f.context(), f.value(),
                        f.suggestion(), file.getFileName()), 1, Integer::sum);
            }
        }
        System.out.printf("%s: %d findings in %d elements of %d files, %s, %d ms%n", edition, findings, elements[0],
                files.size(), byProblem, (System.nanoTime() - time) / 1_000_000);
        details.forEach((k, v) -> System.out.println("  " + v + "x " + k));
        assertTrue(findings < elements[0] * 0.001, findings + " findings in " + elements[0] + " elements");
    }
}
