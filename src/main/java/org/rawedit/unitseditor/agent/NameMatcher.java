package org.rawedit.unitseditor.agent;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/**
 * Maps what a language model or a person calls something to the names that exist.
 * <p>
 * Small models paraphrase names: "x-wing squadron" stands for {@code Rebel_X-Wing_Squadron}. An exact match always wins,
 * a similar one is only accepted if it is clearly the best. Otherwise the caller gets the closest names to choose from.
 */
public final class NameMatcher {

    private static final double ACCEPT = 0.82;
    private static final double GAP = 0.08;
    private static final double SUGGEST = 0.5;

    /**
     * @param match       the name that is meant, or {@code null} if that is not clear
     * @param suggestions the closest names, best first, if there is no match
     */
    public record Result(String match, List<String> suggestions) {
    }

    private record Scored(String name, double score) {
    }

    private NameMatcher() {
    }

    public static Result match(String wanted, Collection<String> names) {
        String flat = flat(wanted);
        for (String name : names) if (name.equalsIgnoreCase(wanted.trim())) return new Result(name, List.of());
        List<String> same = names.stream().filter(n -> flat(n).equals(flat)).toList();
        if (same.size() == 1) return new Result(same.getFirst(), List.of());

        List<Scored> ranked = rank(wanted, names);
        if (!ranked.isEmpty() && ranked.getFirst().score >= ACCEPT
                && (ranked.size() == 1 || ranked.get(1).score < ranked.getFirst().score - GAP)) {
            return new Result(ranked.getFirst().name, List.of());
        }
        return new Result(null, ranked.stream().limit(8).map(Scored::name).toList());
    }

    /**
     * The names similar to a search text, best first.
     */
    public static List<String> search(String wanted, Collection<String> names, int limit) {
        return rank(wanted, names).stream().limit(limit).map(Scored::name).toList();
    }

    private static List<Scored> rank(String wanted, Collection<String> names) {
        List<String> words = words(wanted);
        String flat = flat(wanted);
        List<Scored> result = new ArrayList<>();
        if (flat.isEmpty()) return result;
        for (String name : names) {
            double score = score(words, flat, name);
            if (score >= SUGGEST) result.add(new Scored(name, score));
        }
        result.sort(Comparator.comparingDouble((Scored s) -> -s.score).thenComparing(s -> s.name.length())
                .thenComparing(s -> s.name));
        return result;
    }

    /** 70 % for how much of the wanted words the name contains, 30 % for how much of the name was wanted. */
    private static double score(List<String> wanted, String wantedFlat, String name) {
        String flat = flat(name);
        double found = 0;
        for (String word : wanted) found += coverage(word, flat);
        found /= wanted.size();
        if (found < 0.4) return 0;
        List<String> words = words(name);
        double used = 0;
        for (String word : words) used += coverage(word, wantedFlat);
        return 0.7 * found + 0.3 * (words.isEmpty() ? 0 : used / words.size());
    }

    /** The share of a word that occurs in a text in pieces of at least three characters. */
    private static double coverage(String word, String text) {
        if (text.contains(word)) return 1;
        int n = word.length();
        int min = Math.min(3, n);
        int covered = 0;
        for (int i = 0; i < n; ) {
            int length = n - i;
            while (length >= min && !text.contains(word.substring(i, i + length))) length--;
            if (length >= min) {
                covered += length;
                i += length;
            } else {
                i++;
            }
        }
        return (double) covered / n;
    }

    private static List<String> words(String text) {
        List<String> result = new ArrayList<>();
        for (String part : text.replaceAll("(?<=[a-z])(?=[A-Z])", " ").toLowerCase(Locale.ROOT)
                .split("[^\\p{L}\\p{N}]+")) {
            if (!part.isEmpty()) result.add(part);
        }
        return result.isEmpty() ? List.of(text.toLowerCase(Locale.ROOT)) : result;
    }

    private static String flat(String text) {
        return text.toLowerCase(Locale.ROOT).replaceAll("[^\\p{L}\\p{N}]+", "");
    }
}
