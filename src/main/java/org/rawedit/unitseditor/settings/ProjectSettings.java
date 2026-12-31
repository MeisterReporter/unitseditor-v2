package org.rawedit.unitseditor.settings;

import org.rawedit.unitseditor.Instance;
import org.rawedit.unitseditor.hardpoints.projectiles.damage.Damage;

import java.util.ArrayList;
import java.util.List;

public class ProjectSettings extends Settings {

    public static final String KEY_PROJECTILE_FILES = "projectileFiles";
    /** Folders of the mods this mod builds upon, the first one has the lowest priority. */
    public static final String KEY_BASE_MODS = "baseMods";
    /** Whether archives count that megafiles.xml does not list. The original game ignores them. */
    public static final String KEY_UNLISTED_ARCHIVES = "unlistedArchives";
    /** Whether the mod is made for EAW Advanced and may use what only that knows. */
    public static final String KEY_EAW_ADVANCED = "eawAdvanced";
    public static final String KEY_DAT_BACKUPS = "datBackups";
    public static final String KEY_MTD_BACKUPS = "mtdBackups";

    public ProjectSettings() {
        super(Instance.project.path() + "/.ue/project.json");
    }

    @Override
    protected void toDefaults() {
        properties.put(KEY_PROJECTILE_FILES, new ArrayList<>(List.of("Projectiles.xml")));
        properties.put(KEY_BASE_MODS, new ArrayList<String>());
        properties.put(KEY_UNLISTED_ARCHIVES, false);
        properties.put(KEY_EAW_ADVANCED, false);
        properties.put(KEY_DAT_BACKUPS, 10);
        properties.put(KEY_MTD_BACKUPS, 1);
    }
}
