package org.rawedit.unitseditor.unit.abilities;

import org.rawedit.unitseditor.Globals;

public class Ability {

    public static final int EMPTY = Globals.EMPTY;

    private double damagePerFrame = EMPTY;
    private double fireFrame = EMPTY;

    private String name = "";

    public Ability() {
    }

    public double getDamagePerFrame() {
        return damagePerFrame;
    }

    public void setDamagePerFrame(double damagePerFrame) {
        this.damagePerFrame = damagePerFrame;
    }

    public double getFireFrame() {
        return fireFrame;
    }

    public void setFireFrame(double fireFrame) {
        this.fireFrame = fireFrame;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }
}
