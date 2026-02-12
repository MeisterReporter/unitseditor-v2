package org.rawedit.unitseditor.global;

import org.rawedit.logging.Logger;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.util.Properties;

@Deprecated
public class OldSettings {

    private static final Logger log = Logger.getClientInstance();

    String workspacePath = "";
    Properties props;

    public static final int FOREGROUND = 0;
    public static final int BACKGROUND = 1;
    public static final int NEVER = 2;

    public static final String[] UPDATE_BEHAVIOR = {
            "FOREGROUND",
            "BACKGROUND",
            "NEVER"
    };

    public static final String WORKSPACE = "workspace";
    public static final String THEME = "theme";
    public static final String PROJECTILE_FILE = "projectile_file";
    public static final String TOOLTIP_TIME = "tooltip_time";
    public static final String SELECTED_LANGUAGE = "language";
    public static final String STANDARD_ARMOR = "standardArmor";
    public static final String STANDARD_SHIELD = "standardShield";
    public static final String STANDARD_SHOOT_TIME = "standardShootTime";
    public static final String STANDARD_BONE_SIZE = "standardBoneSize";
    public static final String DONT_SHOW_AGAIN_NO_INTERNET = "internetDontShowAgain";
    public static final String EXCLUDE_PROJECTILES = "excludeProjectiles";
    public static final String CHECK_FOR_UPDATES_ON_START = "checkForUpdatesOnStart";
    public static final String SHOW_PATCH_NOTES = "showPatchNotes";
    public static final String SKIP_UPDATE = "skipUpdate";
    public static final String EDITOR_FONT_SIZE = "editorFontSize";
    public static final String CALCULATE_FIRE_PULSE_COUNT = "calculateFirePulseCount";
    public static final String PATH_TO_PROJECTILE_AUTO_TEXT_TOOLTIP = "pathToProjectileAutoTooltip";
    public static final String PATH_TO_PROJECTILE_AUTO_SOUND = "pathToProjectileAutoSound";
    public static final String USE_LEGACY_DMG_CALCULATION = "useLegacyDamageCalculation";
    public static final String CALCULATE_AVERAGE_WITH_ENERGY = "calculateAverageWithEnergy";
    public static final String MAKE_DAT_BACKUPS = "makeDatBackups";
    public static final String MAKE_MTD_BACKUPS = "makeMtdBackups";
    public static final String LOADING_LOG_WITH_COLORS = "loadingLogWithColors";
    // Theme Configuring
    public static final String CUSTOM_THEME = "customTheme";
    public static final String CUSTOM_ACCENT_COLOR = "customAccentColor";
    public static final String CUSTOM_SELECTION_COLOR = "customSelectionColor";
    public static final String CUSTOM_FONT_SIZE_PERCENT = "customFontSizePercent";
    public static final String CUSTOM_SYSTEM_PREFERENCES = "customSystemPreferences";
    public static final String CUSTOM_SYSTEM_THEME = "customSystemTheme";
    public static final String CUSTOM_SYSTEM_ACCENT_COLOR = "customSystemAccentColor";
    public static final String CUSTOM_SYSTEM_SELECTION_COLOR = "customSystemSelectionColor";
    public static final String CUSTOM_SYSTEM_FONT_SIZE = "customSystemFontSize";

    public static final String PATH = System.getProperty("user.home") + "/config.properties";

    public OldSettings(String path, Properties properties) {
        this.workspacePath = path;
        this.props = properties;
    }

    public static OldSettings readSettings() {
        OldSettings settings = null;
        Properties properties = new Properties();
        try {
            if (new File(PATH).exists()) {
                properties.load(new FileInputStream(PATH));
                settings = new OldSettings(properties.getProperty(WORKSPACE), properties);
            }
        } catch (IOException e) {
            log.error(e);
        }
        return settings;
    }

    public static void writeSettings(String property, String content) {
        Properties properties = new Properties();
        try {
            if (new File(PATH).exists()) {
                properties.load(new FileInputStream(PATH));
            }
            properties.setProperty(property, content);
            OutputStream out = new FileOutputStream(PATH);
            properties.store(out, "Settings");
        } catch (IOException e) {
            log.error(e);
        }
    }

    public static String getProperty(String property) {
        Properties properties = new Properties();
        try {
            if (new File(PATH).exists()) {
                properties.load(new FileInputStream(PATH));
                return properties.getProperty(property);
            }
        } catch (IOException e) {
            log.error(e);
        }
        return "Property not found";
    }

    public boolean hasAllSettings() {
        Properties properties = new Properties();
        return properties.getProperty(WORKSPACE) != null && properties.getProperty(
                THEME) != null && properties.getProperty(PROJECTILE_FILE) != null;
    }

    public String getWorkspacePath() {
        return workspacePath;
    }

    public Properties getProps() {
        return props;
    }

    public void setWorkspacePath(String workspacePath) {
        this.workspacePath = workspacePath;
    }
}
