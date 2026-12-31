package org.rawedit.unitseditor.petroglyph.files.mtd;

import net.npe.tga.TGAFile;
import org.jetbrains.annotations.Nullable;
import org.rawedit.logging.Logger;
import org.rawedit.unitseditor.global.Backup;
import org.rawedit.unitseditor.petroglyph.files.mtd.file.MTDFile;
import org.rawedit.unitseditor.petroglyph.files.mtd.file.MTDTableRecord;
import org.rawedit.unitseditor.petroglyph.files.texture.TextureImage;
import org.rawedit.unitseditor.settings.ProjectSettings;
import org.rawedit.unitseditor.settings.SettingsManager;
import org.rawedit.unitseditor.util.file.FileUtil;

import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * A texture atlas: the table of its images ({@code .mtd}) and the texture ({@code .tga}). The game uses it for the icons
 * of the user interface.
 * <p>
 * Without files, or if they are damaged, the directory is empty and {@link #isLoaded()} is false.
 */
public class MegaTextureDirectory {

    private static final Logger log = Logger.getClientInstance();

    /** Transparent pixels around each image, so that filtering does not mix in its neighbours. */
    private static final int BORDER = 1;
    /** Largest texture size of Direct3D 9 hardware still in use. */
    private static final int MAXIMUM_SIZE = 16384;

    private final File mtdFile;
    private final File tgaFile;

    private MTDFile textureDirectory = new MTDFile();
    private TGAFile texture;

    /**
     * An edit that can be undone. It keeps only the pixels it changed, because an atlas can have several hundred
     * megabytes.
     */
    public final class Change {
        private final List<MTDTableRecord> before = textureDirectory.getRecords();
        private List<MTDTableRecord> after;
        private final int oldWidth = texture.getWidth();
        private final int oldHeight = texture.getHeight();
        private int newWidth;
        private int newHeight;
        private final List<Patch> patches = new ArrayList<>();

        private record Patch(int x, int y, int width, int height, int[] before, int[] after) {
        }

        private void write(int x, int y, int width, int height, int[] pixels) {
            patches.add(new Patch(x, y, width, height, texture.getPixels(x, y, width, height), pixels));
            texture.writeImage(x, y, width, height, pixels);
        }

        private Change finish() {
            after = textureDirectory.getRecords();
            newWidth = texture.getWidth();
            newHeight = texture.getHeight();
            return this;
        }

        public void undo() {
            for (Patch patch : patches.reversed()) {
                texture.writeImage(patch.x, patch.y, patch.width, patch.height, patch.before);
            }
            texture.resize(oldWidth, oldHeight);
            textureDirectory.restore(before);
        }

        public void redo() {
            texture.resize(newWidth, newHeight);
            for (Patch patch : patches) {
                texture.writeImage(patch.x, patch.y, patch.width, patch.height, patch.after);
            }
            textureDirectory.restore(after);
        }
    }

    public MegaTextureDirectory(String workspace) {
        this(
                FileUtil.findSubFile(new File(workspace), "Art", "Textures", "Mt_commandbar.mtd"),
                FileUtil.findSubFile(new File(workspace), "Art", "Textures", "Mt_commandbar.tga")
        );
    }

    public MegaTextureDirectory(File mtd, File tga) {
        mtdFile = mtd;
        tgaFile = tga;
        if (!mtd.isFile() || !tga.isFile()) {
            log.info("No texture atlas found at: " + mtd.getAbsolutePath());
            return;
        }
        Backup.backupFiles(
                new File(System.getProperty("user.home"), "/.ue/Backup/MTD/"),
                SettingsManager
                        .getInstance()
                        .getProject(ProjectSettings.class)
                        .getInt(ProjectSettings.KEY_MTD_BACKUPS),
                mtd,
                tga
        );
        try {
            TGAFile image = new TGAFile(Files.readAllBytes(tga.toPath()));
            textureDirectory = MTDFile.read(Files.readAllBytes(mtd.toPath()));
            texture = image;
        } catch (IOException e) {
            log.error("Loading the texture atlas " + mtd.getName() + " failed: " + e.getMessage());
        }
    }

    /**
     * An atlas from memory, e.g. from an archive. It has to be saved with {@link #saveFiles(File, File)}.
     */
    public MegaTextureDirectory(byte[] mtd, byte[] tga) throws IOException {
        mtdFile = null;
        tgaFile = null;
        texture = new TGAFile(tga);
        textureDirectory = MTDFile.read(mtd);
    }

    /**
     * Reads the atlas again if the given table belongs to it, e.g. after it was saved by an editor.
     */
    public void reload(File mtd) {
        if (mtdFile == null || !mtdFile.getAbsoluteFile().equals(mtd.getAbsoluteFile())) {
            return;
        }
        try {
            TGAFile image = new TGAFile(Files.readAllBytes(tgaFile.toPath()));
            textureDirectory = MTDFile.read(Files.readAllBytes(mtdFile.toPath()));
            texture = image;
        } catch (IOException e) {
            log.error("Loading the texture atlas " + mtd.getName() + " failed: " + e.getMessage());
        }
    }

    public boolean isLoaded() {
        return texture != null;
    }

    /**
     * Adds an image or replaces the one with the same name. The atlas grows if there is no space left.
     *
     * @return the edit for undo, null if no atlas is loaded
     *
     * @throws IllegalStateException if the atlas cannot grow any more
     */
    public @Nullable Change addTexture(String key, BufferedImage image) {
        if (texture == null) {
            return null;
        }
        return addTexture(key, TextureImage.of(image));
    }

    public @Nullable Change addTexture(String key, TextureImage image) {
        if (texture == null) {
            return null;
        }
        Change change = new Change();
        int width = image.width();
        int height = image.height();
        MTDTableRecord old = textureDirectory.getRecord(key);
        if (old != null && old.xExtend() == width && old.yExtend() == height) {
            change.write(old.xPosition(), old.yPosition(), width, height, image.pixels());
            return change.finish();
        }
        String name = key;
        if (old != null) {
            name = old.name();
            clear(change, old);
        }
        int[] position = findFreeArea(width + BORDER * 2, height + BORDER * 2, old);
        while (position == null) {
            // Sizes stay powers of two
            int newWidth = texture.getWidth() <= texture.getHeight() ? texture.getWidth() * 2 : texture.getWidth();
            int newHeight = texture.getWidth() <= texture.getHeight() ? texture.getHeight() : texture.getHeight() * 2;
            if (newWidth > MAXIMUM_SIZE || newHeight > MAXIMUM_SIZE) {
                change.finish().undo();
                throw new IllegalStateException("The texture atlas has no space left for " + key);
            }
            texture.resize(newWidth, newHeight);
            position = findFreeArea(width + BORDER * 2, height + BORDER * 2, old);
        }
        MTDTableRecord record = new MTDTableRecord(name, position[0] + BORDER, position[1] + BORDER, width, height, 1);
        change.write(record.xPosition(), record.yPosition(), width, height, image.pixels());
        if (old != null) {
            textureDirectory.replaceRecord(old, record);
        } else {
            textureDirectory.addRecord(record);
        }
        return change.finish();
    }

    /**
     * Removes images and clears their pixels.
     */
    public Change removeTextures(List<MTDTableRecord> records) {
        Change change = new Change();
        for (MTDTableRecord record : records) {
            textureDirectory.removeRecord(record);
            clear(change, record);
        }
        return change.finish();
    }

    public Change renameTexture(MTDTableRecord record, String name) {
        Change change = new Change();
        textureDirectory.replaceRecord(record, record.withName(name));
        return change.finish();
    }

    /**
     * Makes the area of an image transparent, except where another image shares the pixels.
     */
    private void clear(Change change, MTDTableRecord record) {
        int x = Math.max(record.xPosition(), 0);
        int y = Math.max(record.yPosition(), 0);
        int width = Math.min(record.xPosition() + record.xExtend(), texture.getWidth()) - x;
        int height = Math.min(record.yPosition() + record.yExtend(), texture.getHeight()) - y;
        if (width <= 0 || height <= 0) {
            return;
        }
        int[] pixels = new int[width * height];
        for (MTDTableRecord other : textureDirectory.getRecords()) {
            if (other == record) continue;
            int left = Math.max(other.xPosition(), x);
            int right = Math.min(other.xPosition() + other.xExtend(), x + width);
            int top = Math.max(other.yPosition(), y);
            int bottom = Math.min(other.yPosition() + other.yExtend(), y + height);
            if (left >= right || top >= bottom) continue;
            int[] shared = texture.getPixels(left, top, right - left, bottom - top);
            for (int row = 0; row < bottom - top; row++) {
                System.arraycopy(shared, row * (right - left), pixels, (top - y + row) * width + left - x,
                        right - left);
            }
        }
        change.write(x, y, width, height, pixels);
    }

    /**
     * The topmost area without images and visible pixels, null if there is none.
     *
     * @param ignored an image whose place may be used again
     */
    private int[] findFreeArea(int width, int height, @Nullable MTDTableRecord ignored) {
        int atlasWidth = texture.getWidth();
        int atlasHeight = texture.getHeight();
        if (width > atlasWidth || height > atlasHeight) {
            return null;
        }
        List<MTDTableRecord> records = textureDirectory.getRecords();
        records.removeIf(record -> record == ignored);
        int[] row = new int[atlasWidth];
        // For each column the number of free pixels directly above and including the current row
        int[] free = new int[atlasWidth];
        for (int y = 0; y < atlasHeight; y++) {
            texture.copyRow(y, row);
            for (MTDTableRecord record : records) {
                if (y >= record.yPosition() && y < record.yPosition() + record.yExtend()) {
                    int from = Math.max(0, Math.min(record.xPosition(), atlasWidth));
                    int to = Math.max(from, Math.min(record.xPosition() + record.xExtend(), atlasWidth));
                    Arrays.fill(row, from, to, -1);
                }
            }
            int run = 0;
            for (int x = 0; x < atlasWidth; x++) {
                free[x] = row[x] >>> 24 == 0 ? free[x] + 1 : 0;
                run = free[x] >= height ? run + 1 : 0;
                if (run == width) {
                    return new int[]{x - width + 1, y - height + 1};
                }
            }
        }
        return null;
    }

    /**
     * The pixels of an image, null if there is none with this name.
     */
    public @Nullable BufferedImage getTexture(@Nullable String key) {
        MTDTableRecord record = textureDirectory.getRecord(key);
        return record == null ? null : getTexture(record);
    }

    public @Nullable BufferedImage getTexture(MTDTableRecord record) {
        if (texture == null || record.xExtend() <= 0 || record.yExtend() <= 0) {
            return null;
        }
        return texture.getImage(record.xPosition(), record.yPosition(), record.xExtend(), record.yExtend());
    }

    public void saveFiles() {
        saveFiles(tgaFile, mtdFile);
    }

    public void saveFiles(File tga, File mtd) {
        if (texture == null) {
            return;
        }
        try {
            texture.saveToFile(tga);
            Files.write(mtd.toPath(), textureDirectory.getBytes());
        } catch (IOException e) {
            log.error(e);
            throw new RuntimeException(e);
        }
    }

    public MTDFile getTextureDirectory() {
        return textureDirectory;
    }

    public @Nullable TGAFile getTexture() {
        return texture;
    }
}
