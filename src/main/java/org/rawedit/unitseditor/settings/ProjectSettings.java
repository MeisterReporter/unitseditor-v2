package org.rawedit.unitseditor.settings;

import org.rawedit.unitseditor.Instance;
import org.rawedit.unitseditor.hardpoints.projectiles.damage.Damage;

import java.util.ArrayList;
import java.util.List;

public class ProjectSettings extends Settings {

    public static final String KEY_PROJECTILE_FILES = "projectileFiles";
    public static final String KEY_DAT_BACKUPS = "datBackups";
    public static final String KEY_MTD_BACKUPS = "mtdBackups";

    public static final String KEY_CALC_SHOOT_TIME = "calcShootTime";
    public static final String KEY_CALC_ARMOR = "calcArmor";
    public static final String KEY_CALC_SHIELD = "calcShield";
    public static final String KEY_EXCLUDED_PROJECTILES = "excludedProjectiles";
    public static final String KEY_CALC_LEGACY = "useLegacyDamageCalc";
    public static final String KEY_USE_ENERGY_FOR_AVERAGE_DAMAGE = "useEnergyForAverageDamage";

    public ProjectSettings() {
        super(Instance.project.path() + "/.ue/project.json");
    }

    @Override
    protected void toDefaults() {
        properties.put(KEY_PROJECTILE_FILES, new ArrayList<>(List.of("Projectiles.xml")));
        properties.put(KEY_DAT_BACKUPS, 10);
        properties.put(KEY_MTD_BACKUPS, 1);
        properties.put(KEY_CALC_SHOOT_TIME, 1);
        properties.put(KEY_CALC_ARMOR, Damage.DEFAULT_ARMOR);
        properties.put(KEY_CALC_SHIELD, Damage.DEFAULT_SHIELD);
        properties.put(KEY_EXCLUDED_PROJECTILES, new ArrayList<>());
        properties.put(KEY_CALC_LEGACY, false);
        properties.put(KEY_USE_ENERGY_FOR_AVERAGE_DAMAGE, false);
    }
}
