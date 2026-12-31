package org.rawedit.unitseditor.data;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class IdentifierIndexTest {

    @TempDir
    Path temp;

    private File file(String name, String content) throws IOException {
        return Files.writeString(temp.resolve(name), content).toFile();
    }

    @Test
    void projectBeatsBaseAndUpdatesReplace() throws IOException {
        IdentifierIndex index = new IdentifierIndex(f -> List.of("KEY"));
        File game = file("game.xml", "<A>\n<SpaceUnit Name=\"X_Wing\"/><HardPoint Name=\"HP\"/></A>");
        File mod = file("mod.xml", "<A><SpaceUnit Name=\"x_wing\"/></A>");
        index.indexBase(List.of(game));
        index.index(List.of(mod), null);
        assertEquals(List.of(mod), index.files(IdentifierIndex.Kind.UNIT, "X_WING"));
        assertEquals(List.of(game), index.files(IdentifierIndex.Kind.HARDPOINT, "hp"));
        assertEquals(2, index.findBase("hp").getFirst().line());
        assertEquals(1, index.find("X_Wing", mod).size());

        file("mod.xml", "<A><SpaceUnit Name=\"Y_Wing\"/><broken></A>");
        index.index(List.of(mod), null);
        assertEquals(List.of(game), index.files(IdentifierIndex.Kind.UNIT, "X_Wing"));
        assertEquals(List.of(mod), index.files(IdentifierIndex.Kind.UNIT, "Y_Wing"), "names before an error count");

        Files.delete(mod.toPath());
        index.index(List.of(mod), null);
        assertTrue(index.files(IdentifierIndex.Kind.UNIT, "Y_Wing").isEmpty());
    }
}
