package org.rawedit.unitseditor.hardpoints.projectiles;

import org.rawedit.logging.Logger;
import org.rawedit.unitseditor.Instance;
import org.rawedit.unitseditor.global.Tags;
import org.rawedit.unitseditor.hardpoints.projectiles.damage.Damage;
import org.rawedit.unitseditor.hardpoints.projectiles.damage.types.DATypeData;
import org.rawedit.unitseditor.settings.ProjectSettings;
import org.rawedit.unitseditor.settings.SettingsManager;
import org.rawedit.unitseditor.settings.UnitEditorSettings;
import org.rawedit.unitseditor.util.EaWUtils;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;

import java.util.List;

public class Projectile {

    private static final Logger log = Logger.getClientInstance();

    public static final int EMPTY = -2;

    private final UnitEditorSettings settings;

    private String name = "";
    private String model = "";
    private String category = "";
    private String damageType = "";
    private String variantOfExistingTypeName = "";

    private double scale = EMPTY;
    private double speed = EMPTY;
    private double rateOfTurn = EMPTY;
    private double maxLift = EMPTY;
    private double flightDistance = EMPTY;
    private double projectileDamage = EMPTY;
    private double blastDamage = EMPTY;
    private double blastRange = EMPTY;
    private double blastAreaDamage = EMPTY;
    private double blastDropoff = EMPTY;
    private double aiPower = EMPTY;

    private int blastVictims = EMPTY;

    private boolean useBlastDropoff = false;
    private boolean shieldDamage = false;
    private boolean hullDamage = false;
    private boolean energyDamage = false;

    private boolean useBlastDropoffInitialized = false;
    private boolean shieldDamageInitialized = false;
    private boolean hullDamageInitialized = false;
    private boolean energyDamageInitialized = false;

    private Projectile variantOfExistingType;

    public double damagePerShot = EMPTY;

    public Damage damage;

    public Projectile(Node projectile) {
        settings = SettingsManager.getInstance().getProject(UnitEditorSettings.class);
        if (projectile == null) {
            log.message("No Projectile Found");
            return;
        }
        name = projectile.getAttributes().getNamedItem("Name").getTextContent();
        NodeList childs = projectile.getChildNodes();
        for (int i = 0; i < childs.getLength(); i++) {
            Node tag = childs.item(i);
            switch (tag.getNodeName().toUpperCase()) {
                case Tags.SPACE_MODEL_NAME:
                    if (tag.getTextContent() == null || tag.getTextContent().isEmpty())
                        break;
                    model = tag.getTextContent().trim();
                    break;
                case Tags.PROJECTILE_CATEGORY:
                    if (tag.getTextContent() == null || tag.getTextContent().isEmpty())
                        break;
                    category = tag.getTextContent().trim();
                    break;
                case Tags.DAMAGE_TYPE:
                    if (tag.getTextContent() == null || tag.getTextContent().isEmpty()) {
                        damageType = Damage.DEFAULT_DAMAGE;
                        break;
                    }
                    damageType = tag.getTextContent().trim();
                    break;
                // Double
                case Tags.SCALE_FACTOR:
                    if (tag.getTextContent() == null || tag.getTextContent().isEmpty())
                        break;
                    scale = Double.parseDouble(tag.getTextContent().trim().replace(",", "."));
                    break;
                case Tags.MAX_SPEED:
                    if (tag.getTextContent() == null || tag.getTextContent().isEmpty())
                        break;
                    speed = Double.parseDouble(tag.getTextContent().trim().replace(",", "."));
                    break;
                case Tags.MAX_RATE_OF_TURN:
                    if (tag.getTextContent() == null || tag.getTextContent().isEmpty())
                        break;
                    rateOfTurn = Double.parseDouble(tag.getTextContent().trim().replace(",", "."));
                    break;
                case Tags.MAX_LIFT:
                    if (tag.getTextContent() == null || tag.getTextContent().isEmpty())
                        break;
                    maxLift = Double.parseDouble(tag.getTextContent().trim().replace(",", "."));
                    break;
                case Tags.PROJECTILE_MAX_FLIGHT_DISTANCE:
                    if (tag.getTextContent() == null || tag.getTextContent().isEmpty())
                        break;
                    flightDistance = Double.parseDouble(tag.getTextContent().trim().replace(",", "."));
                    break;
                case Tags.PROJECTILE_DAMAGE:
                    if (tag.getTextContent() == null || tag.getTextContent().isEmpty())
                        break;
                    projectileDamage = Double.parseDouble(tag.getTextContent().trim().replace(",", "."));
                    break;
                case Tags.PROJECTILE_BLAST_AREA_DAMAGE:
                    if (tag.getTextContent() == null || tag.getTextContent().isEmpty())
                        break;
                    blastDamage = Double.parseDouble(tag.getTextContent().trim().replace(",", "."));
                    break;
                case Tags.PROJECTILE_BLAST_AREA_RANGE:
                    if (tag.getTextContent() == null || tag.getTextContent().isEmpty())
                        break;
                    blastRange = Double.parseDouble(tag.getTextContent().trim().replace(",", "."));
                    break;
                case Tags.PROJECTILE_BLAST_AREA_DROPOFF_TIERS:
                    if (tag.getTextContent() == null || tag.getTextContent().isEmpty())
                        break;
                    blastDropoff = Double.parseDouble(tag.getTextContent().trim().replace(",", "."));
                    break;
                case Tags.AI_COMBAT_POWER:
                    if (tag.getTextContent() == null || tag.getTextContent().isEmpty())
                        break;
                    aiPower = Double.parseDouble(tag.getTextContent().trim().replace(",", "."));
                    break;
                // Integer
                case Tags.PROJECTILE_BLAST_AREA_MAX_VICTIMS:
                    if (tag.getTextContent() == null || tag.getTextContent().isEmpty())
                        break;
                    blastVictims = (int) Double.parseDouble(tag.getTextContent().trim().replace(",", "."));
                    break;
                // Boolean
                case Tags.PROJECTILE_BLAST_AREA_DROPOFF:
                    if (tag.getTextContent() == null || tag.getTextContent().isEmpty())
                        break;
                    useBlastDropoff = Boolean.parseBoolean(tag.getTextContent().trim());
                    useBlastDropoffInitialized = true;
                    break;
                case Tags.PROJECTILE_DOES_ENERGY_DAMAGE:
                    if (tag.getTextContent() == null || tag.getTextContent().isEmpty())
                        break;
                    energyDamage = EaWUtils.yesNoToBoolean(tag.getTextContent().trim());
                    energyDamageInitialized = true;
                    break;
                case Tags.PROJECTILE_DOES_HITPOINT_DAMAGE:
                    if (tag.getTextContent() == null || tag.getTextContent().isEmpty())
                        break;
                    hullDamage = EaWUtils.yesNoToBoolean(tag.getTextContent().trim());
                    hullDamageInitialized = true;
                    break;
                case Tags.PROJECTILE_DOES_SHIELD_DAMAGE:
                    if (tag.getTextContent() == null || tag.getTextContent().isEmpty())
                        break;
                    shieldDamage = EaWUtils.yesNoToBoolean(tag.getTextContent().trim());
                    shieldDamageInitialized = true;
                    break;
                // Variant of Existing Type
                case Tags.VARIANT_OF_EXISTING_TYPE:
                    if (tag.getTextContent() == null || tag.getTextContent().isEmpty())
                        break;
                    variantOfExistingTypeName = tag.getTextContent().trim();
                    ProjectileData data = Instance.getProjectileData();
                    if (data != null) {
                        log.debug("Searching Variant of Existing Type: " + variantOfExistingTypeName);
                        variantOfExistingType = data.loadProjectileByName(variantOfExistingTypeName, null);

                        if (variantOfExistingType != null) {
                            log.debug("Found Variant: " + variantOfExistingTypeName);
                        } else {
                            log.warning("Variant " + variantOfExistingTypeName + " could not be found");
                        }
                    }
                    break;
            }
        }
        // Loading non set Parameters from Variant from Existing Type
        loadFromExistingType();
        // Calculate Damage
        damagePerShot = blastDamage + projectileDamage;
        blastAreaDamage = blastDamage * blastDropoff;
        // Setting Default
        if (damageType.isEmpty())
            damageType = Damage.DEFAULT_DAMAGE;
        double dmg = projectileDamage;
        if (projectileDamage == EMPTY) {
            dmg = blastDamage;
        }
        damage = new Damage(dmg,
                DATypeData.findModByDamageAndArmor(damageType, settings.getString(UnitEditorSettings.KEY_CALC_ARMOR)),
                DATypeData.findModByDamageAndArmor(damageType, settings.getString(UnitEditorSettings.KEY_CALC_SHIELD))
        );
        damage.setDoesHPDamage(hullDamage);
        damage.setDoesShieldDamage(shieldDamage);
        damage.setDoesEnergyDamage(energyDamage);
        damage.recalculateDamage();
    }

    public Damage makeNewDamage(String armor, String shield) {
        double dmg = projectileDamage;
        if (projectileDamage == EMPTY) dmg = blastDamage;
        return new Damage(dmg, DATypeData.findModByDamageAndArmor(damageType, armor),
                DATypeData.findModByDamageAndArmor(damageType, shield));
    }

    public void loadFromExistingType() {
        if (!variantOfExistingTypeName.isEmpty()) {
            if (variantOfExistingType != null) {
                // String
                if (model.isBlank()) {
                    model = variantOfExistingType.model;
                }
                if (category.isBlank()) {
                    category = variantOfExistingType.category;
                }
                if (damageType.isBlank()) {
                    damageType = variantOfExistingType.damageType;
                }
                // Double
                if (scale == EMPTY) {
                    scale = variantOfExistingType.scale;
                }
                if (speed == EMPTY) {
                    speed = variantOfExistingType.speed;
                }
                if (rateOfTurn == EMPTY) {
                    rateOfTurn = variantOfExistingType.rateOfTurn;
                }
                if (maxLift == EMPTY) {
                    maxLift = variantOfExistingType.maxLift;
                }
                if (flightDistance == EMPTY) {
                    flightDistance = variantOfExistingType.flightDistance;
                }
                if (projectileDamage == EMPTY) {
                    projectileDamage = variantOfExistingType.projectileDamage;
                }
                if (blastDamage == EMPTY) {
                    blastDamage = variantOfExistingType.blastDamage;
                }
                if (blastRange == EMPTY) {
                    blastRange = variantOfExistingType.blastRange;
                }
                if (blastAreaDamage == EMPTY) {
                    blastAreaDamage = variantOfExistingType.blastAreaDamage;
                }
                if (blastDropoff == EMPTY) {
                    blastDropoff = variantOfExistingType.blastDropoff;
                }
                if (aiPower == EMPTY) {
                    aiPower = variantOfExistingType.aiPower;
                }
                // Integer
                if (blastVictims == EMPTY) {
                    blastVictims = variantOfExistingType.blastVictims;
                }
                // Booleans
                if (!useBlastDropoffInitialized) {
                    useBlastDropoff = variantOfExistingType.useBlastDropoff;
                    useBlastDropoffInitialized = true;
                }
                if (!shieldDamageInitialized) {
                    shieldDamage = variantOfExistingType.shieldDamage;
                    shieldDamageInitialized = true;
                }
                if (!hullDamageInitialized) {
                    hullDamage = variantOfExistingType.hullDamage;
                    hullDamageInitialized = true;
                }
                if (!energyDamageInitialized) {
                    energyDamage = variantOfExistingType.energyDamage;
                    energyDamageInitialized = true;
                }
            }
        }
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getModel() {
        return model;
    }

    public void setModel(String model) {
        this.model = model;
    }

    public String getCategory() {
        return category;
    }

    public void setCategory(String category) {
        this.category = category;
    }

    public double getScale() {
        return scale;
    }

    public void setScale(double scale) {
        this.scale = scale;
    }

    public double getSpeed() {
        return speed;
    }

    public void setSpeed(double speed) {
        this.speed = speed;
    }

    public double getRateOfTurn() {
        return rateOfTurn;
    }

    public void setRateOfTurn(double rateOfTurn) {
        this.rateOfTurn = rateOfTurn;
    }

    public double getMaxLift() {
        return maxLift;
    }

    public void setMaxLift(double maxLift) {
        this.maxLift = maxLift;
    }

    public double getFlightDistance() {
        return flightDistance;
    }

    public void setFlightDistance(double flightDistance) {
        this.flightDistance = flightDistance;
    }

    public double getBlastDamage() {
        return blastDamage;
    }

    public void setBlastDamage(int blastDamage) {
        this.blastDamage = blastDamage;
    }

    public double getBlastRange() {
        return blastRange;
    }

    public void setBlastRange(int blastRange) {
        this.blastRange = blastRange;
    }

    public double getBlastDropoff() {
        return blastDropoff;
    }

    public void setBlastDropoff(double blastDropoff) {
        this.blastDropoff = blastDropoff;
    }

    public int getBlastVictims() {
        return blastVictims;
    }

    public void setBlastVictims(int blastVictims) {
        this.blastVictims = blastVictims;
    }

    public double getAiPower() {
        return aiPower;
    }

    public void setAiPower(double aiPower) {
        this.aiPower = aiPower;
    }

    public boolean isUseBlastDropoff() {
        return useBlastDropoff;
    }

    public void setUseBlastDropoff(boolean useBlastDropoff) {
        this.useBlastDropoff = useBlastDropoff;
    }

    public String getDamageType() {
        return damageType;
    }

    public void setDamageType(String damageType) {
        this.damageType = damageType;
    }

    public double getProjectileDamage() {
        return projectileDamage;
    }

    public void setProjectileDamage(double projectileDamage) {
        this.projectileDamage = projectileDamage;
    }

    public boolean isShieldDamage() {
        return shieldDamage;
    }

    public void setShieldDamage(boolean shieldDamage) {
        this.shieldDamage = shieldDamage;
    }

    public boolean isHullDamage() {
        return hullDamage;
    }

    public void setHullDamage(boolean hullDamage) {
        this.hullDamage = hullDamage;
    }

    public boolean isEnergyDamage() {
        return energyDamage;
    }

    public void setEnergyDamage(boolean energyDamage) {
        this.energyDamage = energyDamage;
    }

    public double getDamagePerShot() {
        return damagePerShot;
    }

    public void setDamagePerShot(double damagePerShot) {
        this.damagePerShot = damagePerShot;
    }

    public double getBlastAreaDamage() {
        return blastAreaDamage;
    }

    public void setBlastAreaDamage(double blastAreaDamage) {
        this.blastAreaDamage = blastAreaDamage;
    }

    public Damage getDamage() {
        return damage;
    }

    public void setDamage(Damage damage) {
        this.damage = damage;
    }

    public boolean isExcluded() {
        List<String> excluded = settings.getList(UnitEditorSettings.KEY_EXCLUDED_PROJECTILES, String.class);
        if (excluded == null || excluded.isEmpty()) {
            return false;
        }
        return excluded.contains(this.getName());
    }

    @Override
    public String toString() {
        return "Projectile [name=" + name + ", model=" + model + ", category=" + category + ", damageType=" + damageType
                + ", scale=" + scale + ", speed=" + speed + ", rateOfTurn=" + rateOfTurn + ", maxLift=" + maxLift
                + ", flightDistance=" + flightDistance + ", blastDamage=" + blastDamage + ", blastRange=" + blastRange
                + ", blastDropoff=" + blastDropoff + ", blastVictims=" + blastVictims + ", aiPower=" + aiPower
                + ", useBlastDropoff=" + useBlastDropoff + "]";
    }
}
