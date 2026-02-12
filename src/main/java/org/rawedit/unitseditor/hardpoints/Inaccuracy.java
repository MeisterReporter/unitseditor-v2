package org.rawedit.unitseditor.hardpoints;

import org.rawedit.unitseditor.Globals;
import org.rawedit.unitseditor.unit.UnitCategory;

public class Inaccuracy {

    private double inaccuracy = Globals.EMPTY;

    private UnitCategory category;

    public Inaccuracy(String category, double amount) {
        this.inaccuracy = amount;
        this.category = new UnitCategory(category);
    }

    public double getInaccuracy() {
        return inaccuracy;
    }

    public void setInaccuracy(double inaccuracy) {
        this.inaccuracy = inaccuracy;
    }

    public UnitCategory getCategory() {
        return category;
    }

    public void setCategory(UnitCategory category) {
        this.category = category;
    }

    @Override
    public String toString() {
        return String.valueOf(category.getCategoryName(category.getCategory())) + ", " + String.valueOf(inaccuracy);
    }
}
