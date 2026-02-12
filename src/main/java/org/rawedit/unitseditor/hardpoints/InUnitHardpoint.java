package org.rawedit.unitseditor.hardpoints;

import org.rawedit.unitseditor.Globals;
import org.rawedit.unitseditor.global.OldSettings;
import org.rawedit.unitseditor.global.Tags;
import org.rawedit.unitseditor.hardpoints.projectiles.Projectile;
import org.rawedit.unitseditor.hardpoints.projectiles.ProjectileData;
import org.rawedit.unitseditor.hardpoints.projectiles.damage.Damage;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;

public class InUnitHardpoint {

    public static final int EMPTY = Globals.EMPTY;

    private String projectiles = "";
    private String fireSound = "";
    private String turretBone = "";
    private String barrelBone = "";
    private String lastProcessedTag = "";

    private float rechargeSeconds = EMPTY;
    private float fireDelay = EMPTY;
    private float fireRange = EMPTY;
    private float rotateExtentDegrees = EMPTY;
    private float elevateExtentDegrees = EMPTY;
    private float overrideDamage = EMPTY;
    private float rotateSpeed = EMPTY;

    private int fireCount = EMPTY;

    private boolean isValid = false;

    private Projectile[] fireProjectiles;

    private InUnitHardpoint() {
    }

    public static InUnitHardpoint findIn(NodeList unitNodes) {
        InUnitHardpoint hp = new InUnitHardpoint();
        // @TODO Load Projectile Data with better architecture
        ProjectileData projData = null;
        if (projData == null) return null;

        for (int x = 0; x < unitNodes.getLength(); x++) {
            Node tag = unitNodes.item(x);
            String content = "";
            switch (tag.getNodeName().toUpperCase()) {
                // Array
                case Tags.PROJECTILE_TYPES:
                    hp.lastProcessedTag = tag.getNodeName();
                    hp.projectiles = tag.getTextContent();
                    if (!hp.projectiles.isBlank()) {
                        String[] projectiles = hp.projectiles.split(",");
                        int len = projectiles.length;
                        if (len > 0) {
                            hp.fireProjectiles = new Projectile[len];
                            for (int i = 0; i < len; i++) {
                                hp.fireProjectiles[i] = projData.loadProjectileByName(projectiles[i], null);
                            }
                        }
                    }
                    break;
                // Integer
                case Tags.PROJECTILE_FIRE_PULSE_COUNT:
                    hp.lastProcessedTag = tag.getNodeName();
                    content = tag.getTextContent();
                    if (!content.isBlank()) {
                        hp.fireCount = Integer.parseInt(content);
                    }
                    break;
                // Float
                case Tags.PROJECTILE_FIRE_PULSE_DELAY_SECONDS:
                    hp.lastProcessedTag = tag.getNodeName();
                    content = tag.getTextContent();
                    if (!content.isBlank()) {
                        hp.fireDelay = Float.parseFloat(content);
                    }
                    break;
                case Tags.PROJECTILE_FIRE_RECHARGE_SECONDS:
                    hp.lastProcessedTag = tag.getNodeName();
                    content = tag.getTextContent();
                    if (!content.isBlank()) {
                        hp.rechargeSeconds = Float.parseFloat(content);
                    }
                    break;
                case Tags.FIRE_RANGE_DISTANCE:
                    hp.lastProcessedTag = tag.getNodeName();
                    content = tag.getTextContent();
                    if (!content.isBlank()) {
                        hp.fireRange = Float.parseFloat(content);
                    }
                    break;
                case Tags.TURRET_ROTATE_SPEED:
                    hp.lastProcessedTag = tag.getNodeName();
                    content = tag.getTextContent();
                    if (!content.isBlank()) {
                        hp.rotateSpeed = Float.parseFloat(content);
                    }
                    break;
                case Tags.TURRET_ROTATE_EXTENT_DEGREES:
                    hp.lastProcessedTag = tag.getNodeName();
                    content = tag.getTextContent();
                    if (!content.isBlank()) {
                        hp.rotateExtentDegrees = Float.parseFloat(content);
                    }
                    break;
                case Tags.TURRET_ELEVATE_EXTENT_DEGREES:
                    hp.lastProcessedTag = tag.getNodeName();
                    content = tag.getTextContent();
                    if (!content.isBlank()) {
                        hp.elevateExtentDegrees = Float.parseFloat(content);
                    }
                    break;
                case Tags.PROJECTILE_DAMAGE:
                    hp.lastProcessedTag = tag.getNodeName();
                    content = tag.getTextContent();
                    if (!content.isBlank()) {
                        hp.overrideDamage = Float.parseFloat(content);
                    }
                    break;
                // Strings
                case Tags.TURRET_BONE_NAME:
                    hp.lastProcessedTag = tag.getNodeName();
                    content = tag.getTextContent();
                    if (!content.isBlank()) {
                        hp.turretBone = content;
                    }
                    break;
                case Tags.BARREL_BONE_NAME:
                    hp.lastProcessedTag = tag.getNodeName();
                    content = tag.getTextContent();
                    if (!content.isBlank()) {
                        hp.barrelBone = content;
                    }
                    break;
                case Tags.SFXEVENT_FIRE:
                    hp.lastProcessedTag = tag.getNodeName();
                    content = tag.getTextContent();
                    if (!content.isBlank()) {
                        hp.fireSound = content;
                    }
                    break;
            }
        }

        hp.validate();

        if (hp.isValid) {
            // Damage calculation per second
            if (hp.fireProjectiles != null && hp.fireProjectiles.length > 0) {
                hp.recalculateDamagePerSecond(
                        Float.parseFloat(OldSettings.getProperty(OldSettings.STANDARD_SHOOT_TIME)));
            }

            return hp;
        } else {
            return null;
        }
    }

    public void validate() {
        isValid = false;

        if (projectiles == null) {
            return;
        }

        if (!projectiles.isEmpty() && fireCount > 0 && rechargeSeconds > 0 && fireDelay >= 0) {
            isValid = true;
        }
    }

    /**
     * CAUTION: For now it only works with one Projectile
     *
     * @param seconds
     */
    public void recalculateDamagePerSecond(float seconds) {
        if (fireProjectiles == null || fireProjectiles.length <= 0) return;

        if (seconds > 0) {
            Projectile fireProjectile = fireProjectiles[0];
            if (Globals.DEBUG)
                System.out.println("Trying to set Damage per " + seconds + " sec for the in unit hardpoint");
            Damage dmg = fireProjectile.getDamage();
            if (dmg == null) {
                System.out.println("ERROR: Damage is null");
                return;
            }
            if (overrideDamage >= 0) dmg.setNormalizedDamage(overrideDamage);
            fireProjectile.setDamage(
                    Damage.calculateDamagePerSeconds(dmg, rechargeSeconds, rechargeSeconds, fireCount, fireDelay,
                            seconds));
        } else {
            System.out.println("INFO: With 0 seconds the damage will always be 0!");
        }
    }

    // Getter and Setter

    public String getFireSound() {
        return fireSound;
    }

    public void setFireSound(String fireSound) {
        this.fireSound = fireSound;
    }

    public String getTurretBone() {
        return turretBone;
    }

    public void setTurretBone(String turretBone) {
        this.turretBone = turretBone;
    }

    public String getBarrelBone() {
        return barrelBone;
    }

    public void setBarrelBone(String barrelBone) {
        this.barrelBone = barrelBone;
    }

    public String getLastProcessedTag() {
        return lastProcessedTag;
    }

    public void setLastProcessedTag(String lastProcessedTag) {
        this.lastProcessedTag = lastProcessedTag;
    }

    public float getRechargeSeconds() {
        return rechargeSeconds;
    }

    public void setRechargeSeconds(float rechargeSeconds) {
        this.rechargeSeconds = rechargeSeconds;
    }

    public float getFireDelay() {
        return fireDelay;
    }

    public void setFireDelay(float fireDelay) {
        this.fireDelay = fireDelay;
    }

    public float getFireRange() {
        return fireRange;
    }

    public void setFireRange(float fireRange) {
        this.fireRange = fireRange;
    }

    public float getRotateExtentDegrees() {
        return rotateExtentDegrees;
    }

    public void setRotateExtentDegrees(float rotateExtentDegrees) {
        this.rotateExtentDegrees = rotateExtentDegrees;
    }

    public float getElevateExtentDegrees() {
        return elevateExtentDegrees;
    }

    public void setElevateExtentDegrees(float elevateExtentDegrees) {
        this.elevateExtentDegrees = elevateExtentDegrees;
    }

    public float getOverrideDamage() {
        return overrideDamage;
    }

    public void setOverrideDamage(float overrideDamage) {
        this.overrideDamage = overrideDamage;
    }

    public float getRotateSpeed() {
        return rotateSpeed;
    }

    public void setRotateSpeed(float rotateSpeed) {
        this.rotateSpeed = rotateSpeed;
    }

    public int getFireCount() {
        return fireCount;
    }

    public void setFireCount(int fireCount) {
        this.fireCount = fireCount;
    }

    public boolean isValid() {
        return isValid;
    }

    public void setValid(boolean isValid) {
        this.isValid = isValid;
    }

    public String getProjectiles() {
        return projectiles;
    }

    public Projectile[] getFireProjectiles() {
        return fireProjectiles;
    }

    @Override
    public String toString() {
        return "InUnitHardpoint [projectiles=" + projectiles + ", rechargeSeconds=" + rechargeSeconds + ", fireDelay="
                + fireDelay + ", fireRange=" + fireRange + ", overrideDamage=" + overrideDamage + ", fireCount="
                + fireCount + "]";
    }

}
