package org.rawedit.unitseditor.unit;

public class DeathClone {

    public String name = "";
    public String modelName = "";
    public String scale = "";
    public String affiliation = "";
    public String removeUponDeath = "";

    public float deathPersistenceDuration = -2f;

    public DeathClone() {

    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getModelName() {
        return modelName;
    }

    public void setModelName(String modelName) {
        this.modelName = modelName;
    }

    public String getScale() {
        return scale;
    }

    public void setScale(String scale) {
        this.scale = scale;
    }

    public String getAffiliation() {
        return affiliation;
    }

    public void setAffiliation(String affiliation) {
        this.affiliation = affiliation;
    }

    public String getRemoveUponDeath() {
        return removeUponDeath;
    }

    public void setRemoveUponDeath(String removeUponDeath) {
        this.removeUponDeath = removeUponDeath;
    }

    public float getDeathPersistenceDuration() {
        return deathPersistenceDuration;
    }

    public void setDeathPersistenceDuration(float deathPersistenceDuration) {
        this.deathPersistenceDuration = deathPersistenceDuration;
    }

}
