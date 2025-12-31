package org.rawedit.unitseditor.util;

import java.util.ArrayList;
import java.util.List;

public class ArrayUtil {

	public static String[] toArray(List<String> array) {
		String[] result = new String[array.size()];
		for(int i = 0; i < array.size(); i++) {
			result[i] = array.get(i);
		}
		return result;
	}
	
	public static ArrayList<String> removeDuplicates(ArrayList<String> list) {
		ArrayList<String> r = new ArrayList<>();
		for(String s : list) {
			if(!r.contains(s)) {
				r.add(s);
			}
		}
		return r;
	}

}
