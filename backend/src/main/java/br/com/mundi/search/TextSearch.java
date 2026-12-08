package br.com.mundi.search;

import java.text.Normalizer;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Set;

public final class TextSearch {
    private static final Set<String> STOPWORDS = Set.of("de", "da", "do", "das", "dos", "sobre", "e", "com", "para");

    private TextSearch() {
    }

    public static String normalize(String value) {
        return Normalizer.normalize(value, Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "").toLowerCase(Locale.ROOT).strip();
    }

    public static List<String> tokens(String text) {
        return Arrays.stream(normalize(text).split("[^a-z0-9]+"))
                .filter(word -> word.length() > 1 && !STOPWORDS.contains(word))
                .map(word -> word.length() > 5 ? word.substring(0, word.length() - 2) : word)
                .toList();
    }

    public static boolean matches(String text, String query) {
        var tokens = tokens(query);
        var normalized = normalize(text);
        return !tokens.isEmpty() && tokens.stream().allMatch(normalized::contains);
    }
}
