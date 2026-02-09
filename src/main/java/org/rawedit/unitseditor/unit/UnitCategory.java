package org.rawedit.unitseditor.unit;

import org.rawedit.logging.Logger;

import java.util.Arrays;
import java.util.List;

public class UnitCategory {

    private static final Logger log = Logger.getClientInstance();

    public static final int EMPTY = -2;

    public static final List<String> categories = Arrays.asList("Structure", "Infantry", "Vehicle", "Air", "Fighter",
            "Bomber", "Transport", "Corvette", "Frigate", "Capital", "Super", "Hero");

    private int category = EMPTY;

    public UnitCategory(String input) {
        category = categories.indexOf(input.replaceAll("\\s+", ""));
        if (category == -1) {
            log.message(input + " does not exist");
        }
    }

    public int getCategoryIndex(String category) {
        return categories.indexOf(category);
    }

    public String getCategoryName(int index) {
        return categories.get(index);
    }

    public int getCategory() {
        return category;
    }

    public String getCategoryName() {
        return categories.get(getCategory());
    }

    public void setCategory(int category) {
        this.category = category;
    }

    @Override
    public String toString() {
        return getCategoryName();
    }
}
