package org.rawedit.unitseditor.hardpoints.projectiles.damage;

import org.rawedit.logging.Logger;
import org.rawedit.unitseditor.hardpoints.projectiles.damage.types.DATypeData;
import org.rawedit.unitseditor.hardpoints.projectiles.damage.types.DTAMod;
import org.rawedit.unitseditor.settings.ProjectSettings;
import org.rawedit.unitseditor.settings.SettingsManager;
import org.rawedit.unitseditor.settings.UnitEditorSettings;

@SuppressWarnings({"unused"})
public class Damage {

    private static final Logger log = Logger.getClientInstance();

    public static final int EMPTY = -2;

    public static final String DEFAULT_DAMAGE = "Damage_Default";
    public static final String DEFAULT_ARMOR = "Armor_Default";
    public static final String DEFAULT_SHIELD = "Shield_Default";

    private double hullDamage = EMPTY;
    private double energyDamage = EMPTY;
    private double shieldDamage = EMPTY;

    private double normalizedDamage = EMPTY;

    private double hullMultiplier = EMPTY;
    private double energyMultiplier = EMPTY;
    private double shieldMultiplier = EMPTY;

    private boolean doesHPDamage = false;
    private boolean doesShieldDamage = false;
    private boolean doesEnergyDamage = false;

    private DTAMod modHull;
    private DTAMod modShield;

    public Damage(double normalizedDamage) {
        this.normalizedDamage = normalizedDamage;
        DTAMod hullDMG = DATypeData.findModByDamageAndArmor(DEFAULT_DAMAGE, DEFAULT_ARMOR);
        DTAMod shieldDMG = DATypeData.findModByDamageAndArmor(DEFAULT_DAMAGE, DEFAULT_SHIELD);
        hullMultiplier = hullDMG.getMod();
        shieldMultiplier = shieldDMG.getMod();
        calculateDamageByValues(normalizedDamage);
    }

    public Damage(double normalizedDamage, DTAMod modHull, DTAMod modShield) {
        this.normalizedDamage = normalizedDamage;
        this.modHull = modHull;
        this.modShield = modShield;
        hullMultiplier = modHull.getMod();
        shieldMultiplier = modShield.getMod();
        calculateDamageByValues(normalizedDamage);
    }

    public void calculateDamageByValues(double normalizedDamage) {
        if (doesHPDamage) {
            hullDamage = normalizedDamage * hullMultiplier;
        } else {
            hullDamage = 0;
        }
        if (doesShieldDamage) {
            shieldDamage = normalizedDamage * shieldMultiplier;
        } else {
            shieldDamage = 0;
        }
        if (doesEnergyDamage) {
            energyDamage = normalizedDamage;
        } else {
            energyDamage = 0;
        }
    }

    public void recalculateDamage() {
        calculateDamageByValues(normalizedDamage);
    }

    public void recalculateDamage(float minTime, float maxTime, int count, float countDelay, float seconds) {
        calculateDamagePerSeconds(this, minTime, maxTime, count, countDelay, seconds);
    }

    public void recalculateDamage(DTAMod modHull, DTAMod modShield) {
        recalculateMods(modHull, modShield);
        calculateDamageByValues(normalizedDamage);
    }

    public void recalculateMods(DTAMod modHull, DTAMod modShield) {
        this.modHull = modHull;
        this.modShield = modShield;
        if (modHull != null) {
            hullMultiplier = modHull.getMod();
        } else {
            log.error("Could not apply modifier 'Hull' because its empty");
        }
        if (modShield != null) {
            shieldMultiplier = modShield.getMod();
        } else {
            log.error("Could not apply modifier 'Shield' because its empty");
        }
    }

    public static Damage calculateDamagePerSeconds(Damage dmg, double minTime, double maxTime, int count,
                                                   double countDelay, double seconds) {
        return calculateDamagePerSeconds(dmg, minTime, maxTime, count, countDelay, seconds, SettingsManager.getInstance()
                .getProject(UnitEditorSettings.class).getBool(UnitEditorSettings.KEY_CALC_LEGACY));
    }

    /**
     * @param legacy counts a volley as one shot, as version 1 did
     */
    public static Damage calculateDamagePerSeconds(Damage dmg, double minTime, double maxTime, int count,
                                                   double countDelay, double seconds, boolean legacy) {
        if (count < 1) {
            log.message("If the count is lower than one it won't shoot, count: " + count);
            return null;
        }
        // Calculate Salvo Time
        double fullSalvoTime = (count - 1) * countDelay;
        // Calculate Reload Time
        double reloadTimeAvg = (maxTime + minTime) / 2;
        double reloadTimeRnd = minTime + (maxTime - minTime) * Math.random();
        // Calculate the Time to Shoot Again
        double timeToShootAgainAvg = fullSalvoTime + reloadTimeAvg;
        double timeToShootAgainRnd = fullSalvoTime + reloadTimeRnd;
        double avgDamage = 0;
        // How often can the Unit fire in the given time
        int multiplier = (int) (Math.floor(seconds / timeToShootAgainAvg));
        // In case of using old Damage Calculation Method set count to 1
        if (legacy) {
            count = 1;
        }
        if (multiplier <= 1) {
            avgDamage = (dmg.normalizedDamage * count);
        } else {
            avgDamage = (dmg.normalizedDamage * count) * multiplier;
        }
        dmg.calculateDamageByValues(avgDamage);
        return dmg;
    }

    public double getHullDamage() {
        return hullDamage;
    }

    public void setHullDamage(double hullDamage) {
        this.hullDamage = hullDamage;
    }

    public double getEnergyDamage() {
        return energyDamage;
    }

    public void setEnergyDamage(double energyDamage) {
        this.energyDamage = energyDamage;
    }

    public double getShieldDamage() {
        return shieldDamage;
    }

    public void setShieldDamage(double shieldDamage) {
        this.shieldDamage = shieldDamage;
    }

    public double getHullMultiplier() {
        return hullMultiplier;
    }

    public void setHullMultiplier(double hullMultiplier) {
        this.hullMultiplier = hullMultiplier;
    }

    public double getEnergyMultiplier() {
        return energyMultiplier;
    }

    public void setEnergyMultiplier(double energyMultiplier) {
        this.energyMultiplier = energyMultiplier;
    }

    public double getShieldMultiplier() {
        return shieldMultiplier;
    }

    public void setShieldMultiplier(double shieldMultiplier) {
        this.shieldMultiplier = shieldMultiplier;
    }

    public DTAMod getModHull() {
        return modHull;
    }

    public void setModHull(DTAMod modHull) {
        this.modHull = modHull;
    }

    public DTAMod getModShield() {
        return modShield;
    }

    public void setModShield(DTAMod modShield) {
        this.modShield = modShield;
    }

    public boolean isDoesHPDamage() {
        return doesHPDamage;
    }

    public void setDoesHPDamage(boolean doesHPDamage) {
        this.doesHPDamage = doesHPDamage;
    }

    public boolean isDoesShieldDamage() {
        return doesShieldDamage;
    }

    public void setDoesShieldDamage(boolean doesShieldDamage) {
        this.doesShieldDamage = doesShieldDamage;
    }

    public boolean isDoesEnergyDamage() {
        return doesEnergyDamage;
    }

    public void setDoesEnergyDamage(boolean doesEnergyDamage) {
        this.doesEnergyDamage = doesEnergyDamage;
    }

    public double getNormalizedDamage() {
        return normalizedDamage;
    }

    public void setNormalizedDamage(double normalizedDamage) {
        this.normalizedDamage = normalizedDamage;
    }

    @Override
    public String toString() {
        return "Damage [hullDamage=" + hullDamage + ", energyDamage=" + energyDamage + ", shieldDamage=" + shieldDamage
                + ", normalizedDamage=" + normalizedDamage + ", hullMultiplier=" + hullMultiplier
                + ", energyMultiplier=" + energyMultiplier + ", shieldMultiplier=" + shieldMultiplier
                + ", doesHPDamage=" + doesHPDamage + ", doesShieldDamage=" + doesShieldDamage + ", doesEnergyDamage="
                + doesEnergyDamage + ", modHull=" + modHull + ", modShield=" + modShield + "]";
    }
}
