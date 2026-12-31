package org.rawedit.unitseditor.petroglyph.files.dat;

import org.rawedit.logging.Logger;
import org.rawedit.unitseditor.global.Backup;
import org.rawedit.unitseditor.petroglyph.files.dat.file.DATEntry;
import org.rawedit.unitseditor.petroglyph.files.dat.file.DATFile;
import org.rawedit.unitseditor.petroglyph.files.dat.file.DATKeyRecord;
import org.rawedit.unitseditor.settings.ProjectSettings;
import org.rawedit.unitseditor.settings.SettingsManager;
import org.rawedit.unitseditor.util.StringUtil;
import org.rawedit.unitseditor.util.file.FileUtil;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;

/**
 * The {@code MasterTextFile} of every language of a mod. A mod without texts yields an empty collection.
 */
public class DATLanguageCollection {

    private static final Logger log = Logger.getClientInstance();
    private static final String PREFIX = "mastertextfile_";

    private final Map<String, DATFile> collection = new LinkedHashMap<>();
    /** The file of each language with the spelling it has on disk. */
    private final Map<String, File> files = new LinkedHashMap<>();

    public DATLanguageCollection(String workspace) {
        File[] textFiles = FileUtil.findSubFile(new File(workspace), "Text").listFiles((dir, name) -> {
            String lower = name.toLowerCase(Locale.ROOT);
            return lower.startsWith(PREFIX) && lower.endsWith(".dat");
        });
        if (textFiles == null || textFiles.length == 0) {
            log.info("No localisation files found in " + workspace);
            return;
        }
        Arrays.sort(textFiles, Comparator.comparing(File::getName, String.CASE_INSENSITIVE_ORDER));
        Backup.backupFiles(
                new File(System.getProperty("user.home"), "/.ue/Backup/DAT/"),
                SettingsManager
                        .getInstance()
                        .getProject(ProjectSettings.class)
                        .getInt(ProjectSettings.KEY_DAT_BACKUPS),
                textFiles
        );

        for (File file : textFiles) {
            try {
                DATFile dat = DATFileParser.parseFile(file);
                putDAT(dat.getLanguage(), dat);
                files.put(dat.getLanguage(), file);
                log.debug("Parsing of file " + file.getName() + " successful");
            } catch (IOException e) {
                log.error("Parsing of file " + file.getName() + " failed: " + e.getMessage());
            }
        }
    }

    /**
     * Adds an entry to all languages, with a placeholder where it still has to be translated.
     *
     * @return the index of the entry in the current language
     */
    public int addEntry(String key, String value, String currentLanguage) {
        int index = -1;
        for (Map.Entry<String, DATFile> entry : collection.entrySet()) {
            if (entry.getKey().equalsIgnoreCase(currentLanguage)) {
                index = entry.getValue().addEntry(key, value);
            } else if (entry.getValue().indexOf(key) == -1) {
                entry.getValue().addEntry(key, "TODO:");
            }
        }
        return index;
    }

    public void putDAT(String language, DATFile dat) {
        collection.put(language.toLowerCase(Locale.ROOT), dat);
    }

    public DATFile getDAT(String language) {
        return collection.get(language.toLowerCase(Locale.ROOT));
    }

    /**
     * Takes over a file that was saved elsewhere, if it belongs to this collection. Entries that were added here and are
     * not saved yet are kept.
     */
    public void update(File file, DATFile dat) {
        files.forEach((language, own) -> {
            if (own.getAbsoluteFile().equals(file.getAbsoluteFile())) {
                DATFile copy = dat.copy();
                copy.setChanged(false);
                DATFile old = collection.get(language);
                if (old.isChanged()) {
                    Set<String> saved = new HashSet<>();
                    dat.getEntries().forEach(entry -> saved.add(entry.key()));
                    for (DATEntry entry : old.getEntries()) {
                        if (!saved.contains(entry.key())) {
                            copy.addEntry(entry.key(), entry.value());
                        }
                    }
                }
                collection.put(language, copy);
            }
        });
    }

    /**
     * Whether a file was loaded into this collection.
     */
    public boolean contains(File file) {
        return files.values().stream().anyMatch(own -> own.getAbsoluteFile().equals(file.getAbsoluteFile()));
    }

    public String getValue(String language, String key) {
        DATFile dat = getDAT(language);
        return dat == null ? null : dat.getValue(key);
    }

    public DATKeyRecord[] getKeys(String language) {
        DATFile dat = getDAT(language);
        return dat == null ? new DATKeyRecord[0] : dat.getKeyTable().toArray(new DATKeyRecord[0]);
    }

    public String[] getKeyStrings(String language) {
        return Arrays.stream(getKeys(language)).map(record -> record.key).toArray(String[]::new);
    }

    public String[] getLanguages() {
        return collection.keySet().toArray(new String[0]);
    }

    public String[] getLanguagesUppercase() {
        return collection.keySet().stream().map(l -> StringUtil.toTitleCase(l, " ")).toArray(String[]::new);
    }

    public void saveToFile(Consumer<String> callback) {
        for (Map.Entry<String, File> entry : files.entrySet()) {
            DATFile dat = collection.get(entry.getKey());
            if (!dat.isChanged()) {
                continue;
            }
            File output = entry.getValue();
            if (callback != null) callback.accept("Writing to File: " + output.getName());
            try {
                Files.write(output.toPath(), dat.getBytes());
                dat.setChanged(false);
            } catch (IOException e) {
                log.error(e);
                throw new RuntimeException(e);
            }
        }
    }
}
