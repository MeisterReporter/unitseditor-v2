package org.rawedit.unitseditor.petroglyph.files.dat;

import org.rawedit.unitseditor.petroglyph.files.dat.file.DATFile;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.Locale;

/**
 * Reads localisation files and derives their language from the file name.
 */
public final class DATFileParser {

    private DATFileParser() {
    }

    /**
     * @throws IOException if the file cannot be read or is damaged
     */
    public static DATFile parseFile(File file) throws IOException {
        return parse(Files.readAllBytes(file.toPath()), file.getName());
    }

    public static DATFile parse(byte[] data, String fileName) throws IOException {
        DATFile dat = DATFile.read(data);
        dat.setLanguage(languageOf(fileName));
        return dat;
    }

    /**
     * The language in names such as {@code MasterTextFile_English.dat}, in lower case.
     */
    public static String languageOf(String fileName) {
        String name = fileName.toLowerCase(Locale.ROOT).replaceFirst("\\.dat$", "");
        return name.substring(name.lastIndexOf('_') + 1);
    }
}
