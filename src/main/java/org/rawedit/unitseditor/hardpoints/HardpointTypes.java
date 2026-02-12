package org.rawedit.unitseditor.hardpoints;

import java.util.Arrays;
import java.util.List;

public class HardpointTypes {

    // Types
    public static final int laser = 0;
    public static final int missile = 1;
    public static final int torpedo = 2;
    public static final int engine = 3;
    public static final int shield = 4;
    public static final int fighterBay = 5;
    public static final int dummy = 6;
    public static final int special = 7;
    public static final int ability = 8;
    public static final int gravity = 9;

    private static final List<String> types = Arrays.asList("HARD_POINT_WEAPON_LASER", "HARD_POINT_WEAPON_MISSILE",
            "HARD_POINT_WEAPON_TORPEDO", "HARD_POINT_ENGINE", "HARD_POINT_SHIELD_GENERATOR", "HARD_POINT_FIGHTER_BAY",
            "HARD_POINT_DUMMY_ART", "HARD_POINT_WEAPON_SPECIAL", "HARD_POINT_ENABLE_SPECIAL_ABILITY",
            "HARD_POINT_TRACTOR_BEAM", "HARD_POINT_GRAVITY_WELL");
    private static final List<String> noWeapons = Arrays.asList("HARD_POINT_ENGINE", "HARD_POINT_SHIELD_GENERATOR",
            "HARD_POINT_FIGHTER_BAY", "HARD_POINT_DUMMY_ART", "HARD_POINT_ENABLE_SPECIAL_ABILITY",
            "HARD_POINT_TRACTOR_BEAM", "HARD_POINT_GRAVITY_WELL");

    public static int getIndexOf(String type) {
        return types.indexOf(type.toUpperCase());
    }

    public static boolean isNoWeapon(String type) {
        return noWeapons.contains(type.toUpperCase());
    }

    public static List<String> getTypes() {
        return types;
    }
}
