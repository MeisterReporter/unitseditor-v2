package org.rawedit.unitseditor.util;

import org.rawedit.logging.Logger;

import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;

public final class LanguageCharset {

    private static final Map<String, Charset> charsetMap = new HashMap<>();
    private static final Logger log = Logger.getClientInstance();

    static {
        charsetMap.put("english", StandardCharsets.ISO_8859_1);
        charsetMap.put("french", StandardCharsets.ISO_8859_1);
        charsetMap.put("german", StandardCharsets.ISO_8859_1);
        charsetMap.put("italian", StandardCharsets.ISO_8859_1);
        charsetMap.put("spanish", StandardCharsets.ISO_8859_1);
    }


    public static Charset getCharset(String language) {
        Charset c = charsetMap.get(language);
        if (c != null) {
            return c;
        }

        log.message("Cannot find charset for language: " + language + ", using UTF-8 instead.");

        return StandardCharsets.UTF_8;
    }
}
