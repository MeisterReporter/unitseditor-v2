package org.rawedit.unitseditor.settings;

import org.rawedit.unitseditor.Instance;
import org.rawedit.unitseditor.hardpoints.projectiles.damage.Damage;

import java.util.ArrayList;
import java.util.List;

public class ProjectSettings extends Settings {

    public static final String KEY_PROJECTILE_FILES = "projectileFiles";
    public static final String KEY_DAT_BACKUPS = "datBackups";
    public static final String KEY_MTD_BACKUPS = "mtdBackups";

    public ProjectSettings() {
        super(Instance.project.path() + "/.ue/project.json");
    }

    @Override
    protected void toDefaults() {
        properties.put(KEY_PROJECTILE_FILES, new ArrayList<>(List.of("Projectiles.xml")));
        properties.put(KEY_DAT_BACKUPS, 10);
        properties.put(KEY_MTD_BACKUPS, 1);
    }
}
