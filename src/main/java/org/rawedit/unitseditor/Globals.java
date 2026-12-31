package org.rawedit.unitseditor;

import java.io.IOException;
import java.io.InputStream;
import java.util.Properties;

public class Globals {

    public static final int SUCCESS = 0;
    public static final int ERROR = -1;
    public static final int EMPTY = -2;
    public static final int MAX_TAG_CHARACTERS = 8000;

    private static final Properties BUILD_INFO = buildInfo();

    /** The version, set in {@code build.gradle.kts}. */
    public static final String VERSION = BUILD_INFO.getProperty("version", "?");
    /** The name of the release, such as 2026.4. */
    public static final String BUILD = BUILD_INFO.getProperty("release", "?");
    public static final String RELEASE = "Pre-Release";

    public static boolean DEBUG = false;

    private static Properties buildInfo() {
        Properties properties = new Properties();
        try (InputStream in = Globals.class.getResourceAsStream("version.properties")) {
            if (in != null) properties.load(in);
        } catch (IOException ignored) {
            // Only the version is unknown then
        }
        return properties;
    }
}
