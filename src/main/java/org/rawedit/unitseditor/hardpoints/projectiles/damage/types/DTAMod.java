package org.rawedit.unitseditor.hardpoints.projectiles.damage.types;

public class DTAMod {

    public static final int EMPTY = -2;

    private String damage = "";
    private String armor = "";

    private float mod = EMPTY;

    public DTAMod(String input) {
        input = input.replaceAll("\\s+", "");
        this.damage = input.split(",")[0];
        this.armor = input.split(",")[1];
        this.mod = Float.parseFloat(input.split(",")[2]);
    }

    public boolean isMod(String damage, String armor) {
        return this.damage.equalsIgnoreCase(damage) && this.armor.equalsIgnoreCase(armor);
    }

    public String getDamage() {
        return damage;
    }

    public void setDamage(String damage) {
        this.damage = damage;
    }

    public String getArmor() {
        return armor;
    }

    public void setArmor(String armor) {
        this.armor = armor;
    }

    public float getMod() {
        return mod;
    }

    public void setMod(float mod) {
        this.mod = mod;
    }

    @Override
    public String toString() {
        return damage + ", " + armor + ", " + mod;
    }
}
