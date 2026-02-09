package org.rawedit.unitseditor.data;

import org.rawedit.unitseditor.util.EaWUtils;

import java.util.Objects;

public class EaWBoolean {

    public enum Variant {
        YES_NO,
        TRUE_FALSE,
    }

    private final Variant variant;

    private boolean value;

    public static EaWBoolean of(String text) {
        text = text.trim();
        if (text.equalsIgnoreCase("Yes") || text.equalsIgnoreCase("No")) {
            return new EaWBoolean(EaWUtils.yesNoToBoolean(text), Variant.YES_NO);
        }
        if (text.equalsIgnoreCase("True") || text.equalsIgnoreCase("False")) {
            return new EaWBoolean(EaWUtils.trueFalseToBoolean(text), Variant.TRUE_FALSE);
        }
        throw new IllegalArgumentException("%s is not a EaWBoolean".formatted(text));
    }

    public EaWBoolean(boolean value, Variant variant) {
        this.value = value;
        this.variant = variant;
    }

    public boolean get() {
        return value;
    }

    public void set(boolean value) {
        this.value = value;
    }

    @Override
    public String toString() {
        return switch (variant) {
            case YES_NO -> EaWUtils.booleanToYesNo(value);
            case TRUE_FALSE -> EaWUtils.booleanToTrueFalse(value);
        };
    }

    @Override
    public boolean equals(Object o) {
        if (!(o instanceof EaWBoolean that)) return false;
        return value == that.value && variant == that.variant;
    }

    @Override
    public int hashCode() {
        return Objects.hash(variant, value);
    }
}
