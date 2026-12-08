package br.com.mundi.search;

import java.text.Normalizer;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Set;

public final class TextSearch {
    private static final Set<String> STOPWORDS = Set.of(
            "de", "da", "do", "das", "dos", "sobre", "e", "com", "para", "a", "o", "as", "os");

    private TextSearch() {
    }

    public static String normalize(String value) {
        return Normalizer.normalize(value, Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "").toLowerCase(Locale.ROOT)
                .replaceAll("[\\p{Z}\\s]+", " ").strip();
    }

    public static List<String> tokens(String text) {
        String normalized = normalize(text)
                .replaceAll("\\b1\\s*[º°o]?\\s*grau\\b", "primeiro grau")
                .replaceAll("\\b2\\s*[º°o]?\\s*grau\\b", "segundo grau");
        return Arrays.stream(normalized.split("[^a-z0-9]+"))
                .filter(word -> !word.isEmpty() && !STOPWORDS.contains(word))
                .distinct().toList();
    }

    public static boolean hasMeaningfulText(String text) {
        return tokens(text).stream().anyMatch(word -> word.matches("[a-z]{2,}"));
    }

    public static boolean matches(String text, String query) {
        return match(text, query, false);
    }

    public static boolean matchesApproximately(String text, String query) {
        return match(text, query, true);
    }

    private static boolean match(String text, String query, boolean approximate) {
        var requested = tokens(query);
        var available = tokens(text);
        return !requested.isEmpty() && requested.stream().allMatch(word -> available.stream()
                .anyMatch(candidate -> singular(word).equals(singular(candidate))
                        || approximate && closeWord(word, candidate)));
    }

    private static String singular(String word) {
        if (word.equals("matrizes")) return "matriz";
        if (word.equals("vetores")) return "vetor";
        if (word.equals("variaveis")) return "variavel";
        if (word.length() > 4 && word.endsWith("oes")) {
            return word.substring(0, word.length() - 3) + "ao";
        }
        if (word.length() > 4 && word.endsWith("s")) {
            return word.substring(0, word.length() - 1);
        }
        return word;
    }

    // Bounded typo tolerance, including adjacent transposition; never fuzzy-match numbers or short words.
    private static boolean closeWord(String left, String right) {
        int shortest = Math.min(left.length(), right.length());
        if (shortest < 4 || !left.matches("[a-z]+") || !right.matches("[a-z]+")) {
            return false;
        }
        int limit = shortest >= 9 ? 2 : 1;
        if (Math.abs(left.length() - right.length()) > limit) {
            return false;
        }
        int[][] distance = new int[left.length() + 1][right.length() + 1];
        for (int i = 0; i <= left.length(); i++) distance[i][0] = i;
        for (int j = 0; j <= right.length(); j++) distance[0][j] = j;
        for (int i = 1; i <= left.length(); i++) {
            for (int j = 1; j <= right.length(); j++) {
                int cost = left.charAt(i - 1) == right.charAt(j - 1) ? 0 : 1;
                distance[i][j] = Math.min(distance[i - 1][j] + 1,
                        Math.min(distance[i][j - 1] + 1, distance[i - 1][j - 1] + cost));
                if (i > 1 && j > 1 && left.charAt(i - 1) == right.charAt(j - 2)
                        && left.charAt(i - 2) == right.charAt(j - 1)) {
                    distance[i][j] = Math.min(distance[i][j], distance[i - 2][j - 2] + 1);
                }
            }
        }
        return distance[left.length()][right.length()] <= limit;
    }
}
