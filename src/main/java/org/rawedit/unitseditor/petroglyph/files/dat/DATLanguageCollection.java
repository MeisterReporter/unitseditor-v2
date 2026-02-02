package org.rawedit.unitseditor.petroglyph.files.dat;

import org.rawedit.logging.Logger;
import org.rawedit.unitseditor.global.Backup;
import org.rawedit.unitseditor.petroglyph.files.dat.file.DATFile;
import org.rawedit.unitseditor.petroglyph.files.dat.file.DATKeyRecord;
import org.rawedit.unitseditor.settings.ProjectSettings;
import org.rawedit.unitseditor.settings.SettingsManager;
import org.rawedit.unitseditor.util.StringUtil;

import java.io.File;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.function.BiConsumer;
import java.util.function.Consumer;

public class DATLanguageCollection {

    private static final Logger log = Logger.getClientInstance();

    private final File TEXT_DIR;

    private final HashMap<String, DATFile> collection;
    private final ArrayList<String> languages;

    public DATLanguageCollection(String workspace) {
        TEXT_DIR = new File(workspace, "/Text/");
        File BACKUP = new File(System.getProperty("user.home"), "/.ue/Backup/DAT/");

        collection = new HashMap<>();
        languages = new ArrayList<>();

        // Backup
        File[] textFiles = TEXT_DIR.listFiles(
                (dir, name) -> name.startsWith("mastertextfile_") && name.endsWith(".dat")
        );
        Backup.backupFiles(
                BACKUP,
                SettingsManager
                        .getInstance()
                        .getProject(ProjectSettings.class)
                        .getInt(ProjectSettings.KEY_DAT_BACKUPS),
                textFiles
        );

        for (File f : TEXT_DIR.listFiles()) {
            String name = f.getName().toLowerCase();
            if (name.endsWith(".dat") && name.startsWith("mastertextfile")) {
                log.debug("Parsing file: " + name);
                DATFileParser parser = new DATFileParser();
                DATFile dat = parser.parseFile(f);
                String lang = name.replace("mastertextfile_", "").replace(".dat", "");

                this.putDAT(lang.toLowerCase(), dat);
                this.languages.add(lang.toLowerCase());
                log.debug("Parsing of file " + name + " successful");

                String error = dat.checkIntegrity();
                if (!error.isEmpty()) log.error(error);
            }
        }
    }

    public int addEntry(String key, String value, String currentLanguage) {
        for (String s : languages) {
            DATFile file = getDAT(s);
            if (s.equalsIgnoreCase(currentLanguage)) {
                file.addEntry(key, value);
            } else {
                file.addEntry(key, "TODO:");
            }
        }

        return Arrays.asList(getKeyStrings(currentLanguage)).indexOf(key);
    }

    public void putDAT(String language, DATFile dat) {
        collection.put(language, dat);
    }

    public DATFile getDAT(String language) {
        return collection.get(language.toLowerCase());
    }

    public String getValue(String language, String key) {
        return collection.get(language.toLowerCase()).getValue(key);
    }

    public DATKeyRecord[] getKeys(String language) {
        return collection.get(language.toLowerCase()).getKeyTable().toArray(new DATKeyRecord[0]);
    }

    public String[] getKeyStrings(String language) {
        DATKeyRecord[] keys = getKeys(language.toLowerCase());
        String[] result = new String[keys.length];

        for (int i = 0; i < keys.length; i++) {
            DATKeyRecord key = keys[i];
            result[i] = key.key;
        }

        return result;
    }

    public String[] getLanguages() {
        return languages.toArray(new String[0]);
    }

    public String[] getLanguagesUppercase() {
        String[] result = new String[languages.size()];

        for (int i = 0; i < result.length; i++) {
            result[i] = StringUtil.toTitleCase(languages.get(i), " ");
        }

        return result;
    }

    public void saveToFile(Consumer<String> callback) {
        for (String lang : languages) {
            try {
                DATFile dat = getDAT(lang);
                if (dat.isChanged()) {
                    String error = dat.checkIntegrity();
                    if (error.isEmpty()) {
                        if (callback != null) callback.accept("Converting to Bytes: " + lang);
                        long getByteTimeBefore = System.currentTimeMillis();
                        byte[] bytes = dat.getBytes();
                        log.debug(
                                "Getting bytes from DATFile " + lang + " took " +
                                        (System.currentTimeMillis() - getByteTimeBefore) + "ms"
                        );

                        long saveTimeBefore = System.currentTimeMillis();
                        File output = new File(TEXT_DIR, "/mastertextfile_" + lang + ".dat");

                        if (callback != null) callback.accept("Writing to File: " + output.getName());
                        Files.write(output.toPath(), bytes);
                        log.debug(
                                "Writing bytes to file " + output.getName() + " took " +
                                        (System.currentTimeMillis() - saveTimeBefore) + "ms"
                        );

                        dat.setChanged(false);
                    } else {
                        log.error(error);
                    }
                } else {
                    log.warning("File " + lang + " was not changed");
                }
            } catch (Exception e) {
                log.error(e);
                throw new RuntimeException(e);
            }
        }
    }
}
