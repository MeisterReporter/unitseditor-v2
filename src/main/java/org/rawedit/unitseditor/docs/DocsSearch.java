package org.rawedit.unitseditor.docs;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Ranked search over the names and descriptions of the documentation.
 */
final class DocsSearch {

    private static final Set<String> STOP_WORDS = Set.of("a", "an", "the", "of", "to", "in", "on", "is", "are", "how",
            "do", "does", "i", "for", "and", "or", "with", "what", "which", "my", "it", "by", "tag", "xml", "lua",
            "function", "set", "change", "can", "that", "me", "find", "when", "from", "be");

    /**
     * Words that fit almost every entry and therefore say little.
     */
    private static final Set<String> GENERIC_WORDS = Set.of("ship", "unit", "object", "game", "value", "name", "type",
            "space", "land", "einheit", "schiff");

    /**
     * Words people use for something the game names differently.
     */
    private static final Map<String, List<String>> SYNONYMS = Map.ofEntries(
            Map.entry("hp", List.of("health")), Map.entry("hitpoint", List.of("health")),
            Map.entry("life", List.of("health")), Map.entry("velocity", List.of("speed")),
            Map.entry("fast", List.of("speed")), Map.entry("price", List.of("cost")),
            Map.entry("money", List.of("credit")), Map.entry("reload", List.of("recharge")),
            Map.entry("cooldown", List.of("recharge")), Map.entry("icon", List.of("icon")),
            Map.entry("vision", List.of("reveal")), Map.entry("sight", List.of("reveal")),
            Map.entry("sound", List.of("sfx")), Map.entry("armour", List.of("armor")),
            Map.entry("colour", List.of("color")), Map.entry("wait", List.of("sleep", "block")),
            Map.entry("weapon", List.of("projectile")), Map.entry("geschwindigkeit", List.of("speed")),
            Map.entry("schaden", List.of("damage")), Map.entry("leben", List.of("health")),
            Map.entry("schild", List.of("shield")), Map.entry("schilde", List.of("shield")),
            Map.entry("reichweite", List.of("range", "distance")), Map.entry("kosten", List.of("cost")),
            Map.entry("bauzeit", List.of("build", "time")), Map.entry("waffe", List.of("projectile", "weapon")),
            Map.entry("panzerung", List.of("armor")), Map.entry("modell", List.of("model")));

    private record Item(DocEntry entry, String key, Set<String> nameWords, double popularity) {
    }

    private static final Pattern FILE_NAME = Pattern.compile("\\s|/|\\.\\w{3}$");

    private final List<Item> items = new ArrayList<>();
    /**
     * Word -> items with it in their description. Built by the first search, because the editors do not need it.
     */
    private volatile Map<String, int[]> words;

    DocsSearch(List<DocEntry> entries) {
        for (DocEntry entry : entries) {
            String name = entry.name();
            String key = key(entry.kind() == DocKind.FILE ? name.substring(name.lastIndexOf('/', name.length() - 2) + 1)
                    : name);
            items.add(new Item(entry, key, new HashSet<>(words(entry.name())),
                    Math.log1p(entry.useCount())));
        }
    }

    /**
     * Name without case and separators.
     */
    static String key(String name) {
        StringBuilder sb = new StringBuilder(name.length());
        for (int i = 0; i < name.length(); i++) {
            char c = name.charAt(i);
            if (Character.isLetterOrDigit(c)) sb.append(Character.toLowerCase(c));
        }
        return sb.toString();
    }

    List<DocEntry> search(String query, int limit) {
        if (query == null || limit <= 0) return List.of();
        String text = query.strip();
        // Accept a method with its class
        int dot = Math.max(text.lastIndexOf('.'), text.lastIndexOf(':'));
        String owner = dot > 0 && !FILE_NAME.matcher(text).find() ? text.substring(0, dot) : null;
        String queryKey = key(owner == null ? text : text.substring(dot + 1));
        if (queryKey.isEmpty()) return List.of();

        List<String> queryWords = new ArrayList<>(new LinkedHashSet<>(words(text)));
        queryWords.removeIf(w -> STOP_WORDS.contains(w) && queryWords.size() > 1);
        double[] scores = new double[items.size()];
        for (int i = 0; i < scores.length; i++) {
            Item item = items.get(i);
            scores[i] = nameScore(item, queryKey, queryWords);
            if (scores[i] == 1000 && item.entry().name().equalsIgnoreCase(text)) scores[i] = 1020;
            if (owner != null && scores[i] > 0 && !item.entry().owner().equalsIgnoreCase(owner)) scores[i] -= 50;
        }
        addDescriptions(scores, queryWords);

        List<Integer> order = new ArrayList<>();
        for (int i = 0; i < scores.length; i++) {
            if (scores[i] > 0) order.add(i);
        }
        order.sort(Comparator.comparingDouble((Integer i) -> -scores[i] - items.get(i).popularity())
                .thenComparing(i -> items.get(i).entry().name()));
        return order.stream().limit(limit).map(i -> items.get(i).entry()).toList();
    }

    private static double nameScore(Item item, String key, List<String> queryWords) {
        String name = item.key();
        if (name.equals(key)) return 1000;
        if (name.startsWith(key) && key.length() >= 2) return 800 - Math.min(100, name.length() - key.length());
        if (!queryWords.isEmpty() && matches(item.nameWords(), queryWords)) {
            return 700 - 8.0 * Math.min(12, item.nameWords().size() - queryWords.size());
        }
        if (key.length() >= 4 && name.contains(key)) return 600 - Math.min(100, name.length() - key.length());
        if (key.length() >= 4) {
            int allowed = Math.min(3, 1 + key.length() / 6);
            int distance = distance(name, key, allowed);
            if (distance <= allowed) return 560 - 40 * distance;
        }
        return 0;
    }

    private static boolean matches(Set<String> nameWords, List<String> queryWords) {
        for (String word : queryWords) {
            if (nameWords.contains(word)) continue;
            List<String> synonyms = SYNONYMS.get(word);
            if (synonyms == null || synonyms.stream().noneMatch(nameWords::contains)) return false;
        }
        return true;
    }

    /**
     * Adds up to about 450 points for words found in the name or the description. Rare words count more.
     */
    private void addDescriptions(double[] scores, List<String> queryWords) {
        if (queryWords.isEmpty()) return;
        Map<String, int[]> index = descriptionIndex();
        double[] found = new double[scores.length];
        double total = 0;
        for (String word : queryWords) {
            Set<String> variants = new LinkedHashSet<>();
            variants.add(word);
            variants.addAll(SYNONYMS.getOrDefault(word, List.of()));
            double rarity = 0;
            Set<Integer> done = new HashSet<>();
            for (String variant : variants) {
                int[] hits = index.get(variant);
                if (hits == null) continue;
                double weight = Math.log(1.0 + (double) scores.length / hits.length);
                if (GENERIC_WORDS.contains(variant)) weight *= 0.3;
                rarity = Math.max(rarity, weight);
                for (int i : hits) {
                    if (done.add(i)) found[i] += weight * (items.get(i).nameWords().contains(variant) ? 1 : 0.45);
                }
            }
            total += rarity == 0 ? Math.log(scores.length) : rarity;
        }
        for (int i = 0; i < scores.length; i++) {
            // Of two equally good descriptions the tag that the game uses often is the more likely one
            if (found[i] > 0) scores[i] = Math.max(scores[i], found[i] / total * (400 + 15 * items.get(i).popularity())
                    // and the shorter name the more general one
                    * (1 - 0.03 * Math.min(8, items.get(i).nameWords().size())));
        }
    }

    private Map<String, int[]> descriptionIndex() {
        Map<String, int[]> result = words;
        if (result == null) {
            synchronized (this) {
                result = words;
                if (result == null) {
                    Map<String, List<Integer>> collected = new HashMap<>();
                    for (int i = 0; i < items.size(); i++) {
                        Item item = items.get(i);
                        Set<String> all = new HashSet<>(words(item.entry().text()));
                        if (item.entry().note() != null) all.addAll(words(item.entry().note()));
                        all.addAll(item.nameWords());
                        for (String word : all) collected.computeIfAbsent(word, k -> new ArrayList<>()).add(i);
                    }
                    result = new HashMap<>(collected.size() * 2);
                    for (Map.Entry<String, List<Integer>> e : collected.entrySet()) {
                        result.put(e.getKey(), e.getValue().stream().mapToInt(Integer::intValue).toArray());
                    }
                    words = result;
                }
            }
        }
        return result;
    }

    /**
     * Splits names and sentences into lower case words without plural endings. {@code MaxSpeed} gives max and speed.
     */
    static List<String> words(String text) {
        List<String> result = new ArrayList<>();
        int start = -1;
        for (int i = 0; i <= text.length(); i++) {
            char c = i < text.length() ? text.charAt(i) : ' ';
            boolean letter = Character.isLetterOrDigit(c);
            boolean hump = letter && start >= 0 && Character.isUpperCase(c) && Character.isLowerCase(text.charAt(i - 1));
            if (start >= 0 && (!letter || hump)) {
                result.add(stem(text.substring(start, i).toLowerCase(Locale.ROOT)));
                start = -1;
            }
            if (letter && start < 0) start = i;
        }
        return result;
    }

    private static String stem(String word) {
        if (word.length() > 3 && word.endsWith("s") && !word.endsWith("ss")) {
            return word.endsWith("ies") ? word.substring(0, word.length() - 3) + "y"
                    : word.substring(0, word.length() - 1);
        }
        return word;
    }

    /**
     * Number of inserted, deleted, replaced or swapped letters between two words.
     *
     * @return the distance, or a larger number than {@code limit} when it is above the limit
     */
    static int distance(String a, String b, int limit) {
        if (Math.abs(a.length() - b.length()) > limit) return limit + 1;
        int[] beforePrevious = new int[b.length() + 1];
        int[] previous = new int[b.length() + 1];
        int[] current = new int[b.length() + 1];
        Arrays.setAll(previous, i -> i);
        for (int i = 1; i <= a.length(); i++) {
            current[0] = i;
            int best = i;
            for (int j = 1; j <= b.length(); j++) {
                int cost = a.charAt(i - 1) == b.charAt(j - 1) ? 0 : 1;
                int value = Math.min(Math.min(current[j - 1], previous[j]) + 1, previous[j - 1] + cost);
                if (i > 1 && j > 1 && a.charAt(i - 1) == b.charAt(j - 2) && a.charAt(i - 2) == b.charAt(j - 1)) {
                    value = Math.min(value, beforePrevious[j - 2] + 1);
                }
                current[j] = value;
                best = Math.min(best, value);
            }
            if (best > limit) return limit + 1;
            int[] swap = beforePrevious;
            beforePrevious = previous;
            previous = current;
            current = swap;
        }
        return previous[b.length()];
    }
}
