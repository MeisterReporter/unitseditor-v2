package org.rawedit.unitseditor.settings;

import org.rawedit.unitseditor.Instance;
import org.rawedit.unitseditor.hardpoints.projectiles.damage.Damage;

import java.util.ArrayList;

public class UnitEditorSettings extends Settings {

    public static final String KEY_CALC_SHOOT_TIME = "calcShootTime";
    public static final String KEY_CALC_ARMOR = "calcArmor";
    public static final String KEY_CALC_SHIELD = "calcShield";
    public static final String KEY_EXCLUDED_PROJECTILES = "excludedProjectiles";
    public static final String KEY_CALC_LEGACY = "useLegacyDamageCalc";
    public static final String KEY_USE_ENERGY_FOR_AVERAGE_DAMAGE = "useEnergyForAverageDamage";

    /** Whether units were last shown as a form. */
    public static final String KEY_SHOW_FORM = "showForm";

    public UnitEditorSettings() {
        super(Instance.project.path() + "/.ue/uniteditor.json");
    }

    /** Settings for one calculation that are never stored. */
    public static UnitEditorSettings forCalculation(double seconds, String armor, String shield) {
        UnitEditorSettings settings = new UnitEditorSettings() {
            @Override
            public void save() {
            }
        };
        settings.set(KEY_CALC_SHOOT_TIME, seconds);
        settings.set(KEY_CALC_ARMOR, armor);
        settings.set(KEY_CALC_SHIELD, shield);
        return settings;
    }

    @Override
    protected void toDefaults() {
        properties.put(KEY_CALC_SHOOT_TIME, 1);
        properties.put(KEY_CALC_ARMOR, Damage.DEFAULT_ARMOR);
        properties.put(KEY_CALC_SHIELD, Damage.DEFAULT_SHIELD);
        properties.put(KEY_EXCLUDED_PROJECTILES, new ArrayList<>());
        properties.put(KEY_CALC_LEGACY, false);
        properties.put(KEY_USE_ENERGY_FOR_AVERAGE_DAMAGE, false);
        properties.put(KEY_SHOW_FORM, true);
    }

}
