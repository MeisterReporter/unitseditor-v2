package org.rawedit.unitseditor.util;

import java.util.regex.Pattern;

public final class StringUtil {

    private static final Pattern NUMBER_PATTERN = Pattern.compile(
            "^[+-]?((\\d+\\.\\d*)|(\\d*\\.\\d+)|(\\d+))(?:[eE][+-]?\\d+)?$");
    private static final Pattern INTEGER_PATTERN = Pattern.compile("^[+-]?\\d+$");

    public static boolean containsOneOf(String string, String... needles) {
        for (String needle : needles) {
            if (string.contains(needle)) {
                return true;
            }
        }
        return false;
    }

    public static String formatTagSnakeCase(String tagName) {
        if (tagName == null || tagName.isEmpty()) return tagName;
        String[] parts = tagName.split("_");
        StringBuilder result = new StringBuilder();
        for (String part : parts) {
            if (!part.isEmpty()) {
                result.append(part.substring(0, 1).toUpperCase())
                        .append(part.substring(1).toLowerCase());
            }
            result.append("_");
        }
        if (!result.isEmpty()) {
            result.deleteCharAt(result.length() - 1);
        }
        return result.toString();
    }

    public static String stripUnknownCharacters(String text) {
        if (text == null) return "";
        return text.replaceAll("[\\p{Cc}\\p{Cs}\\p{Co}\\p{Cn}]", "");
    }

    public static int[] offsetToLineColumn(String text, int offset) {
        if (text == null) text = "";
        int len = text.length();
        int limit = Math.max(0, Math.min(offset, len));

        int line = 1;
        int col = 1;

        for (int i = 0; i < limit; i++) {
            char c = text.charAt(i);
            if (c == '\n') {
                line++;
                col = 1;
            } else if (c == '\r') {
                // handle CR or CRLF
                line++;
                col = 1;
                if (i + 1 < limit && text.charAt(i + 1) == '\n') {
                    i++; // skip LF of CRLF
                }
            } else {
                col++;
            }
        }

        return new int[]{line, col};
    }

    public static String toTitleCase(String givenString, String wordDivider) {
        String[] arr = givenString.split(wordDivider);
        StringBuilder result = new StringBuilder();

        for (int i = 0; i < arr.length; i++) {
            result.append(Character.toUpperCase(arr[i].charAt(0))).append(arr[i].substring(1).toLowerCase())
                    .append((i != arr.length - 1) ? "_" : "");
        }
        return result.toString();
    }

    public static String extractDigits(String s) {
        return s.replaceAll("[^0-9]", "");
    }

    public static void printMatrix3x3(double[][] rM) {
        System.out.println("==== Matrix Print ====");
        for (int x = 0; x < 3; x++) {
            for (int y = 0; y < 3; y++) {
                System.out.print(rM[x][y] + " ");
            }
            System.out.println();
        }
        System.out.println();
    }

    public static boolean isNumber(String s) {
        if (s == null) return false;
        return NUMBER_PATTERN.matcher(s.trim()).matches();
    }

    public static boolean isByte(String s) {
        if (!isIntegerFormat(s)) return false;
        try {
            Byte.parseByte(s.trim());
            return true;
        } catch (NumberFormatException ex) {
            return false;
        }
    }

    public static boolean isShort(String s) {
        if (!isIntegerFormat(s)) return false;
        try {
            Short.parseShort(s.trim());
            return true;
        } catch (NumberFormatException ex) {
            return false;
        }
    }

    public static boolean isInt(String s) {
        if (!isIntegerFormat(s)) return false;
        try {
            Integer.parseInt(s.trim());
            return true;
        } catch (NumberFormatException ex) {
            return false;
        }
    }

    public static boolean isLong(String s) {
        if (!isIntegerFormat(s)) return false;
        try {
            Long.parseLong(s.trim());
            return true;
        } catch (NumberFormatException ex) {
            return false;
        }
    }

    public static boolean isFloat(String s) {
        if (s == null) return false;
        String t = s.trim();
        if (!NUMBER_PATTERN.matcher(t).matches()) return false;
        try {
            float f = Float.parseFloat(t);
            return !Float.isInfinite(f) && !Float.isNaN(f);
        } catch (NumberFormatException ex) {
            return false;
        }
    }

    public static boolean isDouble(String s) {
        if (s == null) return false;
        String t = s.trim();
        if (!NUMBER_PATTERN.matcher(t).matches()) return false;
        try {
            double d = Double.parseDouble(t);
            return !Double.isInfinite(d) && !Double.isNaN(d);
        } catch (NumberFormatException ex) {
            return false;
        }
    }

    // -------------------
    // Internal Methods --
    // -------------------

    private static boolean isIntegerFormat(String s) {
        if (s == null) return false;
        return INTEGER_PATTERN.matcher(s.trim()).matches();
    }
}
