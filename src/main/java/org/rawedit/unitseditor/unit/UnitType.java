package org.rawedit.unitseditor.unit;

public class UnitType {

    public static final String[] UNIT_TYPES = {
            "SpaceUnit",
            "UniqueUnit",
            "GroundUnit",
            "GroundInfantery",
            "GroundCompany",
            "HeroUnit",
            "HeroCompany",
            "StarBase"
    };

    public static final int CONTAINER = -1;
    public static final int SPACE_UNIT = 0;
    public static final int UNIQUE_UNIT = 1;
    public static final int GROUND_UNIT = 2;
    public static final int GROUND_INFANTERY = 3;
    public static final int GROUND_COMPANY = 4;
    public static final int HERO_UNIT = 5;
    public static final int HERO_COMPANY = 6;
    public static final int STAR_BASE = 7;

    private static int currentType = -2;

    public UnitType(String typeTag) {
        switch (typeTag.toLowerCase()) {
            case "spaceunit":
                currentType = SPACE_UNIT;
                break;
            case "uniqueunit":
                currentType = UNIQUE_UNIT;
                break;
            case "groundunit":
                currentType = GROUND_UNIT;
                break;
            case "groundinfantery":
                currentType = GROUND_INFANTERY;
                break;
            case "groundcompany":
                currentType = GROUND_COMPANY;
                break;
            case "herounit":
                currentType = HERO_UNIT;
                break;
            case "herocompany":
                currentType = HERO_COMPANY;
                break;
            case "starbase":
                currentType = STAR_BASE;
                break;
        }
    }

    public static boolean isType(String input) {
        return switch (input.toLowerCase()) {
            case "spaceunit" -> true;
            case "uniqueunit" -> true;
            case "groundunit" -> true;
            case "groundinfantery" -> true;
            case "groundcompany" -> true;
            case "herounit" -> true;
            case "herocompany" -> true;
            case "starbase" -> true;
            default -> false;
        };
    }

    public int getType() {
        return currentType;
    }

    public String getStringType() {
        return switch (currentType) {
            case SPACE_UNIT -> "SpaceUnit";
            case UNIQUE_UNIT -> "UniqueUnit";
            case GROUND_UNIT -> "GroundUnit";
            case GROUND_INFANTERY -> "GroundInfantery";
            case GROUND_COMPANY -> "GroundCompany";
            case HERO_UNIT -> "HeroUnit";
            case HERO_COMPANY -> "HeroCompany";
            case STAR_BASE -> "StarBase";
            default -> null;
        };
    }

    public boolean isSpaceUnit() {
        return switch (currentType) {
            case SPACE_UNIT -> true;
            case UNIQUE_UNIT -> true;
            case STAR_BASE -> true;
            case HERO_UNIT -> true;
            default -> false;
        };
    }

    public boolean isGroundUnit() {
        return switch (currentType) {
            case GROUND_COMPANY -> true;
            case GROUND_INFANTERY -> true;
            case GROUND_UNIT -> true;
            default -> false;
        };
    }

}
