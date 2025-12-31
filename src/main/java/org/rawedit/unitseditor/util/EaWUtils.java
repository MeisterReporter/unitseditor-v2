package org.rawedit.unitseditor.util;

public class EaWUtils {

    public static boolean yesNoToBoolean(String input) {
        return input.trim().equalsIgnoreCase("yes");
    }

    public static String booleanToYesNo(boolean input) {
        if (input) {
            return "Yes";
        } else {
            return "No";
        }
    }

}
