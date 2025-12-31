package org.rawedit.unitseditor.util;

public class StringUtil {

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
	
}
