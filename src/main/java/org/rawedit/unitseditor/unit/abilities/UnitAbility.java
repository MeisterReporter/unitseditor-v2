package org.rawedit.unitseditor.unit.abilities;

import org.rawedit.unitseditor.Globals;
import org.rawedit.unitseditor.global.Tags;

import java.util.HashMap;

public class UnitAbility {

    public static final int EMPTY = Globals.EMPTY;
    private boolean disableMovement = false;
    private boolean supportAutofire = false;
    private double rechargeSeconds = EMPTY;
    private double expirationSeconds = EMPTY;
    private String type = "";
    private String activatedAbilityName = "";
    private HashMap<String, Double> modMultiplier = new HashMap<>();
    private Ability activatedAbility = null;

    public UnitAbility() {

    }

    public double getDamage() {
        double damage = 0;
        if (type.equals(TYPES.SUPER_LASER.toString()) || type.equals(TYPES.ENERGY_WEAPON.toString())) {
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

    public enum TYPES {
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
