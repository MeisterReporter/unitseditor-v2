package org.rawedit.unitseditor.util;

import java.util.AbstractMap;
import java.util.Collections;
import java.util.List;
import java.util.function.Function;

/**
 * Utility class for flexible fuzzy string matching.
 *
 * <p>This class provides generic fuzzy search helpers that work with any object type by
 * extracting a comparable string using a provided extractor function. It exposes methods to find the single best match
 * or a list of ranked matches based on a combined similarity score.</p>
 *
 * <p>The matching algorithm combines several heuristics:
 * - Levenshtein distance (weighted) - prefix match bonus - contains/subsequence bonus - word-based partial
 * matching</p>
 *
 * <p>The minimum score threshold filters out low-confidence matches.</p>
 */
public final class FuzzySearchUtil {

    private static final double MIN_SCORE_THRESHOLD = 0.6;

    private FuzzySearchUtil() {
        ErrorUtil.throwUtilityClass(this);
    }

    /**
     * Finds the best matching item from a list using a custom extractor function.
     *
     * @param items      the list of items to search
     * @param searchTerm the search term to match against (case-insensitive)
     * @param extractor  function that extracts a comparable string value from an item
     * @param <T>        the type of elements in the items list
     *
     * @return the best matching item, or null if none found or input invalid
     */
    public static <T> T findBestMatch(List<T> items, String searchTerm,
                                      Function<T, String> extractor) {
        return findBestMatch(items, searchTerm, extractor, MIN_SCORE_THRESHOLD);
    }

    /**
     * Finds the best matching item from a list using a custom extractor function.
     *
     * @param items      the list of items to search
     * @param searchTerm the search term to match against (case-insensitive)
     * @param extractor  function that extracts a comparable string value from an item
     * @param threshold  Value that defines how high the score must be to match
     * @param <T>        the type of elements in the items list
     *
     * @return the best matching item, or null if none found or input invalid
     */
    public static <T> T findBestMatch(List<T> items, String searchTerm,
                                      Function<T, String> extractor, double threshold) {
        if (searchTerm == null || searchTerm.trim().isEmpty() || items.isEmpty()) {
            return null;
        }

        String search = searchTerm.trim().toLowerCase();
        T bestMatch = null;
        double bestScore = 0;

        for (T item : items) {
            String itemValue = extractor.apply(item).toLowerCase();
            double score = calculateMatchScore(search, itemValue);
            // System.out.println("Item: " + itemValue + ", Score: " + score);

            if (score > bestScore && score > threshold) {
                bestScore = score;
                bestMatch = item;
            }
        }

        return bestMatch;
    }

    /**
     * Finds multiple matches and returns them sorted by relevance (highest first).
     *
     * @param items      the list of items to search
     * @param searchTerm the search term to match against (case-insensitive)
     * @param extractor  function that extracts a comparable string value from an item
     * @param <T>        the type of elements in the items list
     *
     * @return a sorted list of matching items (best matches first); empty list if none or input invalid
     */
    public static <T> List<T> findMatches(List<T> items, String searchTerm,
                                                    Function<T, String> extractor) {
        return findMatches(items, searchTerm, extractor, MIN_SCORE_THRESHOLD);
    }

    /**
     * Finds multiple matches and returns them sorted by relevance (highest first).
     *
     * @param items      the list of items to search
     * @param searchTerm the search term to match against (case-insensitive)
     * @param extractor  function that extracts a comparable string value from an item
     * @param threshold  Value that defines how high the score must be to match
     * @param <T>        the type of elements in the items list
     *
     * @return a sorted list of matching items (best matches first); empty list if none or input invalid
     */
    public static <T> List<T> findMatches(List<T> items, String searchTerm,
                                                    Function<T, String> extractor, double threshold) {
        if (searchTerm == null || searchTerm.trim().isEmpty() || items.isEmpty()) {
            return Collections.emptyList();
        }

        String search = searchTerm.trim().toLowerCase();

        return items.stream()
                .map(item -> new AbstractMap.SimpleEntry<>(item,
                        calculateMatchScore(search, extractor.apply(item).toLowerCase())))
                .filter(entry -> entry.getValue() > threshold)
                .sorted((a, b) -> Double.compare(b.getValue(), a.getValue()))
                .map(AbstractMap.SimpleEntry::getKey)
                .toList();
    }

    /**
     * Calculates a combined similarity score between the search term and an item value.
     *
     * <p>The returned score is normalized to the range [0,1]. Different heuristics are
     * weighted and combined to produce a single relevance score.</p>
     *
     * @param searchTerm the normalized (lowercase, trimmed) search string
     * @param itemValue  the normalized (lowercase) item string
     *
     * @return a combined similarity score between 0.0 and 1.0
     */
    private static double calculateMatchScore(String searchTerm, String itemValue) {
        double score = 0;

        // Word-based partial matching contribution (45% - erhöht!)
        double wordMatchScore = calculateWordMatchScore(searchTerm, itemValue);
        score += wordMatchScore * 0.45;

        // Levenshtein distance contribution (25% - reduziert)
        int levenshtein = levenshteinDistance(searchTerm, itemValue);
        double maxLen = Math.max(searchTerm.length(), itemValue.length());
        double levenshteinScore = 1.0 - (levenshtein / maxLen);
        score += levenshteinScore * 0.25;

        // Prefix match bonus (15% - reduziert)
        if (itemValue.startsWith(searchTerm)) {
            score += 0.15;
        }

        // Contains/subsequence bonus (15% - gleich)
        if (itemValue.contains(searchTerm)) {
            score += 0.15;
        }

        // System.out.println("Search %s, Value %s, Score %f".formatted(searchTerm, itemValue, score));

        return Math.min(score, 1.0);
    }

    /**
     * Evaluates how many words from the search term match words in the item value.
     *
     * <p>Splits both strings by whitespace, hyphen and underscore. A match counts if an
     * item word starts with the search word, if they are equal, or if the Levenshtein distance is <= 1.</p>
     *
     * @param searchTerm normalized search term
     * @param itemValue  normalized item value
     *
     * @return a relative score in [0,1] representing the fraction of search words that matched
     */
    private static double calculateWordMatchScore(String searchTerm, String itemValue) {
        String[] itemWords = itemValue.split("[\\s\\-_]+");
        String[] searchWords = searchTerm.split("[\\s\\-_]+");

        // Wenn alle Wörter matchen, gib perfekten Score
        int matches = 0;
        for (String searchWord : searchWords) {
            for (String itemWord : itemWords) {
                if (searchWord.equals(itemWord) ||
                        itemWord.startsWith(searchWord) ||
                        levenshteinDistance(searchWord, itemWord) <= 1) {
                    matches++;
                    break;
                }
            }
        }

        return Math.min((double) matches / searchWords.length, 1.0);
    }

    /**
     * Computes the Levenshtein distance between two strings.
     *
     * <p>Classic dynamic programming implementation. Distance is the minimum number of
     * single-character edits required to change one string into the other.</p>
     *
     * @param s1 first string
     * @param s2 second string
     *
     * @return the Levenshtein distance (non-negative integer)
     */
    private static int levenshteinDistance(String s1, String s2) {
        int[][] dp = new int[s1.length() + 1][s2.length() + 1];

        for (int i = 0; i <= s1.length(); i++) {
            dp[i][0] = i;
        }
        for (int j = 0; j <= s2.length(); j++) {
            dp[0][j] = j;
        }

        for (int i = 1; i <= s1.length(); i++) {
            for (int j = 1; j <= s2.length(); j++) {
                int cost = s1.charAt(i - 1) == s2.charAt(j - 1) ? 0 : 1;
                dp[i][j] = Math.min(Math.min(
                        dp[i - 1][j] + 1,
                        dp[i][j - 1] + 1
                ), dp[i - 1][j - 1] + cost);
            }
        }

        return dp[s1.length()][s2.length()];
    }
}