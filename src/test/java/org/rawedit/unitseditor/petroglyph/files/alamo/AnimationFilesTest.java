package org.rawedit.unitseditor.petroglyph.files.alamo;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.rawedit.unitseditor.petroglyph.files.alamo.animation.AnimationFiles;
import org.rawedit.unitseditor.vfs.ResourceProvider;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class AnimationFilesTest {

    @TempDir
    Path folder;

    @BeforeEach
    void createFiles() throws IOException {
        for (String name : List.of("RV_X.ALO", "Rv_x_D.alo", "RV_X_IDLE_00.ALA", "rv_x_move_endone_00.ala",
                "RV_X_D_DIE_00.ALA", "RV_XY_IDLE_00.ALA")) {
            Files.createFile(folder.resolve(name));
        }
    }

    private List<String> labelsOf(String model, ResourceProvider resources) {
        return AnimationFiles.findAnimations(folder.resolve(model).toFile(), resources).stream()
                .map(AnimationFiles.Entry::label).toList();
    }

    @Test
    void animationsOfAModel() {
        assertEquals(List.of("IDLE_00", "move_endone_00"), labelsOf("RV_X.ALO", null));
        assertEquals(List.of("DIE_00"), labelsOf("Rv_x_D.alo", null));
    }

    @Test
    void animationsOfTheGame() {
        Set<String> archive = Set.of("Data/Art/Models/RV_X_IDLE_00.ALA", "Data/Art/Models/RV_X_FW_DIE_01.ALA");
        ResourceProvider resources = new ResourceProvider() {
            @Override
            public byte[] read(String path) {
                return null;
            }

            @Override
            public boolean exists(String path) {
                return archive.contains(path);
            }
        };
        List<AnimationFiles.Entry> entries = AnimationFiles.findAnimations(folder.resolve("RV_X.ALO").toFile(),
                resources);
        assertEquals(List.of("FW_DIE_01", "IDLE_00", "move_endone_00"),
                entries.stream().map(AnimationFiles.Entry::label).toList());
        // The file next to the model replaces the one of the game
        assertNotNull(entries.get(1).file());
        assertNull(entries.get(0).file());
    }

    @Test
    void modelOfAnAnimation() {
        File file = AnimationFiles.findModelFile(folder.resolve("RV_X_D_DIE_00.ALA").toFile());
        assertEquals("Rv_x_D.alo", file.getName());
        assertEquals("RV_X.ALO", AnimationFiles.findModelFile(folder.resolve("RV_X_IDLE_00.ALA").toFile()).getName());
        assertNull(AnimationFiles.findModelFile(folder.resolve("RV_XY_IDLE_00.ALA").toFile()));
    }
}
