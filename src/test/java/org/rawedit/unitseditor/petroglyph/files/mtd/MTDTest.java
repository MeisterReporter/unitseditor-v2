package org.rawedit.unitseditor.petroglyph.files.mtd;

import org.junit.jupiter.api.Test;
import org.rawedit.unitseditor.petroglyph.GameData;
import org.rawedit.unitseditor.petroglyph.files.mtd.file.MTDFile;
import org.rawedit.unitseditor.petroglyph.files.mtd.file.MTDTableRecord;
import org.rawedit.unitseditor.petroglyph.files.texture.TextureImage;
import org.rawedit.unitseditor.petroglyph.files.texture.TgaCodec;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assumptions.assumeFalse;

class MTDTest {

    private static MegaTextureDirectory emptyAtlas(int size) throws IOException {
        byte[] tga = TgaCodec.write(new TextureImage(size, size, new int[size * size]), true, false, false);
        return new MegaTextureDirectory(new MTDFile().getBytes(), tga);
    }

    private static TextureImage filled(int width, int height, int color) {
        int[] pixels = new int[width * height];
        Arrays.fill(pixels, color);
        return new TextureImage(width, height, pixels);
    }

    private static int[] pixels(MegaTextureDirectory atlas, String name) {
        MTDTableRecord record = atlas.getTextureDirectory().getRecord(name);
        return atlas.getTexture().getPixels(record.xPosition(), record.yPosition(), record.xExtend(),
                record.yExtend());
    }

    @Test
    void tablesAreWrittenIdentically() throws IOException {
        var files = GameData.find("mtd");
        assumeFalse(files.isEmpty());
        int records = 0;
        for (GameData.Entry entry : files) {
            byte[] data = entry.read();
            MTDFile file = MTDFile.read(data);
            assertArrayEquals(data, file.getBytes(), entry.fileName());
            records += file.getRecords().size();
        }
        System.out.printf("%d MTD files with %d records are identical%n", files.size(), records);
    }

    @Test
    void namesIgnoreCaseAndExtension() {
        MTDFile file = new MTDFile();
        file.addRecord(new MTDTableRecord("I_Button_A.tga", 0, 0, 1, 1, 1));
        file.addRecord(new MTDTableRecord("i_button_a.TGA", 5, 0, 1, 1, 1));
        assertEquals(5, file.getRecord("I_BUTTON_A").xPosition());
        assertEquals(5, file.getRecord("i_button_a.dds").xPosition());
        assertNull(file.getRecord("I_BUTTON"));
        assertNull(file.getRecord(null));
    }

    @Test
    void imagesDoNotOverlapAndTheAtlasGrows() throws IOException {
        MegaTextureDirectory atlas = emptyAtlas(64);
        for (int i = 0; i < 40; i++) {
            assertNotNull(atlas.addTexture("image_" + i + ".tga", filled(10 + i % 7, 12 + i % 5, 0xFF000000 | i + 1)));
        }
        for (int i = 0; i < 40; i++) {
            int color = 0xFF000000 | i + 1;
            assertFalse(Arrays.stream(pixels(atlas, "image_" + i)).anyMatch(pixel -> pixel != color));
        }
        int width = atlas.getTexture().getWidth();
        assertEquals(1, Integer.bitCount(width));
        assertEquals(1, Integer.bitCount(atlas.getTexture().getHeight()));
        // Invisible images take their space as well
        atlas.addTexture("invisible.tga", filled(20, 20, 0));
        atlas.addTexture("visible.tga", filled(20, 20, -1));
        assertFalse(Arrays.stream(pixels(atlas, "invisible")).anyMatch(pixel -> pixel != 0));
    }

    @Test
    void everyEditCanBeUndone() throws IOException {
        MegaTextureDirectory atlas = emptyAtlas(32);
        atlas.addTexture("first.tga", filled(20, 20, 0xFF112233));
        List<int[]> states = new ArrayList<>();
        List<List<MTDTableRecord>> tables = new ArrayList<>();
        List<MegaTextureDirectory.Change> changes = new ArrayList<>();
        List<java.util.function.Supplier<MegaTextureDirectory.Change>> edits = List.of(
                () -> atlas.addTexture("second.tga", filled(30, 30, 0xFF445566)),
                () -> atlas.addTexture("FIRST", filled(20, 20, 0xFF778899)),
                () -> atlas.addTexture("first.tga", filled(8, 40, 0xFFAABBCC)),
                () -> atlas.renameTexture(atlas.getTextureDirectory().getRecord("second"), "renamed.tga"),
                () -> atlas.removeTextures(atlas.getTextureDirectory().getRecords())
        );
        states.add(atlas.getTexture().toTextureImage().pixels().clone());
        tables.add(atlas.getTextureDirectory().getRecords());
        for (var edit : edits) {
            changes.add(edit.get());
            states.add(atlas.getTexture().toTextureImage().pixels().clone());
            tables.add(atlas.getTextureDirectory().getRecords());
        }
        for (int i = edits.size() - 1; i >= 0; i--) {
            changes.get(i).undo();
            assertArrayEquals(states.get(i), atlas.getTexture().toTextureImage().pixels(), "undo " + i);
            assertEquals(tables.get(i), atlas.getTextureDirectory().getRecords());
        }
        for (int i = 0; i < edits.size(); i++) {
            changes.get(i).redo();
            assertArrayEquals(states.get(i + 1), atlas.getTexture().toTextureImage().pixels(), "redo " + i);
            assertEquals(tables.get(i + 1), atlas.getTextureDirectory().getRecords());
        }
    }

    @Test
    void savedAtlasIsReadAgain() throws IOException {
        MegaTextureDirectory atlas = emptyAtlas(128);
        atlas.addTexture("a.tga", filled(33, 17, 0x80402010));
        File folder = GameData.workFolder("mtd").toFile();
        File tga = new File(folder, "test.tga");
        File mtd = new File(folder, "test.mtd");
        atlas.saveFiles(tga, mtd);
        MegaTextureDirectory read = new MegaTextureDirectory(Files.readAllBytes(mtd.toPath()),
                Files.readAllBytes(tga.toPath()));
        assertArrayEquals(pixels(atlas, "a"), pixels(read, "a"));
    }
}
