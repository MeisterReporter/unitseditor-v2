package org.rawedit.unitseditor.petroglyph.files.mtd;

import net.npe.tga.TGAFile;
import org.rawedit.logging.Logger;
import org.rawedit.unitseditor.global.Backup;
import org.rawedit.unitseditor.petroglyph.files.mtd.file.MTDFile;
import org.rawedit.unitseditor.petroglyph.files.mtd.file.MTDTableRecord;
import org.rawedit.unitseditor.settings.ProjectSettings;
import org.rawedit.unitseditor.settings.SettingsManager;
import org.rawedit.unitseditor.util.file.FileUtil;

import java.awt.image.BufferedImage;
import java.io.File;
import java.io.FileOutputStream;

public class MegaTextureDirectory {

    private static final Logger log = Logger.getClientInstance();

    private final File MTD;
    private final File TGA;

    private MTDFile textureDirectory;
    private TGAFile texture;

    public MegaTextureDirectory(String workspace) {
        MTD = FileUtil.findSubFile(new File(workspace), "Art", "Textures", "Mt_commandbar.mtd");
        TGA = FileUtil.findSubFile(new File(workspace), "Art", "Textures", "Mt_commandbar.tga");
        File BACKUP = new File(System.getProperty("user.home"), "/.ue/Backup/MTD/");
        // Backup
        Backup.backupFiles(
                BACKUP,
                SettingsManager
                        .getInstance()
                        .getProject(ProjectSettings.class)
                        .getInt(ProjectSettings.KEY_MTD_BACKUPS),
                MTD,
                TGA
        );

        if (MTD.exists() && TGA.exists()) {
            // Parse MTD File
            MTDFileParser parser = new MTDFileParser();
            textureDirectory = parser.parseFile(MTD);
            // Create TGA File
            texture = new TGAFile(TGA);
        } else {
            if (!MTD.exists()) log.info("No .MTD File found at: " + MTD.getAbsolutePath());
            if (!TGA.exists()) log.info("No .TGA File found at: " + TGA.getAbsolutePath());
        }
    }

    public MegaTextureDirectory(File mtd, File tga) {
        MTD = mtd;
        TGA = tga;
        File BACKUP = new File(System.getProperty("user.home"), "/.ue/Backup/MTD/");
        // Backup
        Backup.backupFiles(
                BACKUP,
                SettingsManager
                        .getInstance()
                        .getProject(ProjectSettings.class)
                        .getInt(ProjectSettings.KEY_MTD_BACKUPS),
                MTD,
                TGA
        );

        if (MTD.exists() && TGA.exists()) {
            // Parse MTD File
            MTDFileParser parser = new MTDFileParser();
            textureDirectory = parser.parseFile(MTD);
            // Create TGA File
            texture = new TGAFile(TGA);
        } else {
            if (!MTD.exists()) log.info("No .MTD File found at: " + MTD.getAbsolutePath());
            if (!TGA.exists()) log.info("No .TGA File found at: " + TGA.getAbsolutePath());
        }
    }

    public void addTexture(String key, BufferedImage image) {
        if (textureDirectory != null && texture != null) {
            if (!textureDirectory.getKeys().contains(key)) {
                MTDTableRecord record = texture.findFreeArea(key, image.getWidth(), image.getHeight());
                log.debug("Adding new texture Entry");
                if (record != null) {
                    if (record.getName().equals(TGAFile.RESIZE)) {
                        log.debug("Image needs to be resized.");
                        texture.resize(texture.getWidth() + record.getXExtend(),
                                texture.getHeight() + record.getYExtend());
                        log.debug("Image resized.");
                        record = texture.findFreeArea(key, image.getWidth(), image.getHeight());
                        log.debug("Found Free Area, proceeding with adding Image.");
                    }

                    textureDirectory.addRecord(record);
                    texture.writeImage(record.getXPosition(), record.getYPosition(), record.getXExtend(),
                            record.getYExtend(),
                            image.getRGB(0, 0, image.getWidth(), image.getHeight(), null, 0, image.getWidth()));
                } else {
                    log.debug("Error while adding Image with Key " + key);
                }
            } else {
                MTDTableRecord record = textureDirectory.getRecord(key);
                if (record.getXExtend() == image.getWidth() && record.getYExtend() == image.getHeight()) {
                    log.debug("Replacing Old Texture");
                    // Edit Existing Image
                    texture.writeImage(record.getXPosition(), record.getYPosition(), record.getXExtend(),
                            record.getYExtend(),
                            image.getRGB(0, 0, image.getWidth(), image.getHeight(), null, 0, image.getWidth()));
                } else {
                    log.debug("Replacing Old Texture and finding new Space");
                    BufferedImage clear = new BufferedImage(record.getXExtend(), record.getYExtend(),
                            BufferedImage.TYPE_INT_ARGB);
                    texture.writeImage(record.getXPosition(), record.getYPosition(), record.getXExtend(),
                            record.getYExtend(),
                            clear.getRGB(0, 0, clear.getWidth(), clear.getHeight(), null, 0, clear.getWidth()));

                    textureDirectory.removeRecord(textureDirectory.getKeys().indexOf(key));
                    // Add new Texture
                    addTexture(key, image);
                }
            }
        }
    }

    public BufferedImage getTexture(String key) {
        MTDTableRecord record = textureDirectory.getRecord(key);
        if (record != null) {
            return texture.getImage(record.getXPosition(), record.getYPosition(), record.getXExtend(),
                    record.getYExtend());
        } else {
            return null;
        }
    }

    public void saveFiles() {
        saveFiles(TGA, MTD);
    }

    public void saveFiles(File tga, File mtd) {
        try {
            if (texture != null && textureDirectory != null) {
                // Save Texture
                texture.saveToFile(tga);

                // Save MTD
                long getByteTimeBefore = System.currentTimeMillis();
                byte[] bytes = textureDirectory.getBytes();
                log.debug(
                        "Getting bytes from MTDFile took " + (System.currentTimeMillis() - getByteTimeBefore) + "ms");

                long saveTimeBefore = System.currentTimeMillis();
                FileOutputStream out = new FileOutputStream(mtd);
                out.write(bytes);
                out.close();
                log.debug(
                        "Writing bytes to file MTDFile took " + (System.currentTimeMillis() - saveTimeBefore) + "ms");
            }
        } catch (Exception e) {
            log.error(e);
            throw new RuntimeException(e);
        }
    }

    public MTDFile getTextureDirectory() {
        return textureDirectory;
    }

    public TGAFile getTexture() {
        return texture;
    }
}
