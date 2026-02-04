package org.rawedit.unitseditor.unit.abilities;

import org.rawedit.unitseditor.Globals;
import org.rawedit.unitseditor.global.Tags;
import org.rawedit.unitseditor.util.EaWUtils;
import org.w3c.dom.Document;
import org.w3c.dom.Element;

import java.util.HashMap;

public class UnitAbility {

    public static final int EMPTY = Globals.EMPTY;

    private final HashMap<String, Double> modMultiplier = new HashMap<>();

    private boolean disableMovement = false;
    private boolean supportAutofire = false;
    private double rechargeSeconds = EMPTY;
    private double expirationSeconds = EMPTY;
    private String type = "";
    private String activatedAbilityName = "";
    private String nameText = "";
    private String descriptionText = "";
    private String iconName = "";
    private String sfxEventActivated = "";
    private String sfxEventLoop = "";
    private Ability activatedAbility = null;

    public UnitAbility() {

    }

    public Element toXml(Document owner) {
        Element ability = owner.createElement(Tags.UNIT_ABILITY);
        Element typeElement = owner.createElement(Tags.TYPE);
        typeElement.setTextContent(type);
        ability.appendChild(typeElement);

        for (String modType : modMultiplier.keySet()) {
            Element modElement = owner.createElement(Tags.MOD_MULTIPLIER);
            modElement.setTextContent("%s, %f".formatted(modType, modMultiplier.get(modType)));
            ability.appendChild(modElement);
        }

        if (!activatedAbilityName.isEmpty()) {
            Element activatedAbilityElement = owner.createElement(Tags.GUI_ACTIVATED_ABILITY_NAME);
            activatedAbilityElement.setTextContent(activatedAbilityName);
            ability.appendChild(activatedAbilityElement);
        }

        if (rechargeSeconds > EMPTY) {
            Element rechargeElement = owner.createElement(Tags.RECHARGE_SECONDS);
            rechargeElement.setTextContent(Double.toString(rechargeSeconds));
            ability.appendChild(rechargeElement);
        }
        if (expirationSeconds > EMPTY) {
            Element expirationElement = owner.createElement(Tags.EXPIRATION_SECONDS);
            expirationElement.setTextContent(Double.toString(expirationSeconds));
            ability.appendChild(expirationElement);
        }

        if (!nameText.isEmpty()) {
            Element nameTextElement = owner.createElement(Tags.ALTERNATE_NAME_TEXT);
            nameTextElement.setTextContent(nameText);
            ability.appendChild(nameTextElement);
        }
        if (!descriptionText.isEmpty()) {
            Element descriptionTextElement = owner.createElement(Tags.ALTERNATE_DESCRIPTION_TEXT);
            descriptionTextElement.setTextContent(descriptionText);
            ability.appendChild(descriptionTextElement);
        }
        if (!iconName.isEmpty()) {
            Element iconNameElement = owner.createElement(Tags.ALTERNATE_ICON_NAME);
            iconNameElement.setTextContent(iconName);
            ability.appendChild(iconNameElement);
        }
        if (!sfxEventActivated.isEmpty()) {
            Element sfxActivatedElement = owner.createElement(Tags.SFXEVENT_GUI_UNIT_ABILITY_ACTIVATED);
            sfxActivatedElement.setTextContent(sfxEventActivated);
            ability.appendChild(sfxActivatedElement);
        }
        if (!sfxEventLoop.isEmpty()) {
            Element sfxLoopElement = owner.createElement(Tags.SFXEVENT_SPECIAL_ABILITY_LOOP);
            sfxLoopElement.setTextContent(sfxEventLoop);
            ability.appendChild(sfxLoopElement);
        }

        Element disableMovementElement = owner.createElement(Tags.DISABLE_MOVEMENT);
        disableMovementElement.setTextContent(EaWUtils.booleanToTrueFalse(disableMovement));
        ability.appendChild(disableMovementElement);
        Element supportAutofireElement = owner.createElement(Tags.SUPPORTS_AUTOFIRE);
        supportAutofireElement.setTextContent(EaWUtils.booleanToTrueFalse(supportAutofire));
        ability.appendChild(supportAutofireElement);
        return ability;
    }

    public double getDamage() {
        double damage = 0;
        if (type.equals(Types.SUPER_LASER.toString()) || type.equals(Types.ENERGY_WEAPON.toString())) {
            if (activatedAbility != null) {
                damage = activatedAbility.getTag(Tags.DAMAGE_PER_FRAME, Double.class)
                        * activatedAbility.getTag(Tags.FIRE_FRAME, Double.class);
            }
        }
        return damage;
    }

    public boolean isDisableMovement() {
        return disableMovement;
    }

    public void setDisableMovement(boolean disableMovement) {
        this.disableMovement = disableMovement;
    }

    public boolean isSupportAutofire() {
        return supportAutofire;
    }

    public void setSupportAutofire(boolean supportAutofire) {
        this.supportAutofire = supportAutofire;
    }

    public double getRechargeSeconds() {
        return rechargeSeconds;
    }

    public void setRechargeSeconds(double rechargeSeconds) {
        this.rechargeSeconds = rechargeSeconds;
    }

    public double getExpirationSeconds() {
        return expirationSeconds;
    }

    public void setExpirationSeconds(double expirationSeconds) {
        this.expirationSeconds = expirationSeconds;
    }

    public String getType() {
        return type;
    }

    public void setType(String type) {
        this.type = type;
    }

    public String getActivatedAbilityName() {
        return activatedAbilityName;
    }

    public void setActivatedAbilityName(String activatedAbilityName) {
        this.activatedAbilityName = activatedAbilityName;
    }

    public HashMap<String, Double> getModMultiplier() {
        return modMultiplier;
    }

    public void addModMultiplier(String type, double value) {
        this.modMultiplier.put(type, value);
    }

    public Ability getActivatedAbility() {
        return activatedAbility;
    }

    public void setActivatedAbility(Ability activatedAbility) {
        this.activatedAbility = activatedAbility;
    }

    public String getNameText() {
        return nameText;
    }

    public void setNameText(String nameText) {
        this.nameText = nameText;
    }

    public String getDescriptionText() {
        return descriptionText;
    }

    public void setDescriptionText(String descriptionText) {
        this.descriptionText = descriptionText;
    }

    public String getIconName() {
        return iconName;
    }

    public void setIconName(String iconName) {
        this.iconName = iconName;
    }

    public String getSfxEventActivated() {
        return sfxEventActivated;
    }

    public void setSfxEventActivated(String sfxEventActivated) {
        this.sfxEventActivated = sfxEventActivated;
    }

    public String getSfxEventLoop() {
        return sfxEventLoop;
    }

    public void setSfxEventLoop(String sfxEventLoop) {
        this.sfxEventLoop = sfxEventLoop;
    }

    public enum Types {
        AREA_EFFECT_CONVERT,
        AREA_EFFECT_HEAL,
        AREA_EFFECT_STUN,
        BARRAGE,
        CABLE_ATTACK,
        CAPTURE_VEHICLE,
        CONCENTRATE_FIRE,
        DEFEND,
        DEPLOY,
        DEPLOY_TROOPERS,
        EJECT_VEHICLE_THIEF,
        ENERGY_WEAPON,
        FIRE_LOBBING_SUPERWEAPON,
        FLAME_THROWER,
        FORCE_LIGHTNING,
        FORCE_TELEKINESIS,
        FORCE_WHIRLWIND,
        FOW_REVEAL_PING,
        HARMONIC_BOMB,
        HUNT,
        INTERDICT,
        INVULNERABILITY,
        ION_CANNON_SHOT,
        JET_PACK,
        LUCKY_SHOT,
        LURE,
        MAXIMUM_FIREPOWER,
        MISSILE_SHIELD,
        POWER_TO_WEAPONS,
        REPLENISH_WINGMEN,
        ROCKET_ATTACK,
        SELF_DESTRUCT,
        SPOILER_LOCK,
        SPREAD_OUT,
        SPRINT,
        STICKY_BOMB,
        SUPER_LASER,
        TARGETED_HACK,
        TARGETED_INVULNERABILITY,
        TARGETED_REPAIR,
        TRACTOR_BEAM,
        TURBO,
        UNTARGETED_STICKY_BOMB,
        WEAKEN_ENEMY
    }
}
