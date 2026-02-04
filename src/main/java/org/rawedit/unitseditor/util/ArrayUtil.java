package org.rawedit.unitseditor.util;

import org.rawedit.unitseditor.data.SeparatedList;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

public final class ArrayUtil {

    public static String[] toArray(List<String> array) {
        String[] result = new String[array.size()];
        for (int i = 0; i < array.size(); i++) {
            result[i] = array.get(i);
        }
        return result;
    }

    public static ArrayList<String> removeDuplicates(ArrayList<String> list) {
        ArrayList<String> r = new ArrayList<>();
        for (String s : list) {
            if (!r.contains(s)) {
                r.add(s);
            }
        }
        return r;
    }

    public static <E> List<E> castListTo(Object list, Class<E> clazz) {
        if (list instanceof List<?> rawList) {
            if (rawList.stream().allMatch(clazz::isInstance)) {
                return rawList.stream()
                        .map(clazz::cast)
                        .toList();
            }
        }
        return null;
    }

    public static <E> SeparatedList<E> toSeparatedList(Stream<E> stream, String delimiter) {
        return new SeparatedList<>(stream.toList(), delimiter);
    }
}
