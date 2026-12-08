import java.util.HashSet;
import java.util.Locale;
import java.util.ArrayList;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class Tokenizer {
    private static final HashSet<String> STOP_WORDS = new HashSet<>(java.util.Arrays.asList(
            "a", "an", "the", "am", "is", "are", "was", "were", "be", "been", "being",
            "at", "by", "for", "from", "in", "into", "of", "on", "to", "with",
            "and", "or", "but", "how"));

    private Tokenizer() { }

    /** Letters/digits form words; punctuation separates them. No stemming. */
    public static HashSet<String> tokenize(String text) {
        HashSet<String> tokens = new HashSet<>();
        for (String word : text.toLowerCase(Locale.ROOT).split("[^\\p{L}\\p{N}]+")) {
            if (!word.isEmpty() && !STOP_WORDS.contains(word)) {
                tokens.add(word); // Repeated words count once, including in queries.
            }
        }
        return tokens;
    }

    /** A query term matches only at the beginning of a retained word. */
    public static boolean matches(String word, String term) {
        return !STOP_WORDS.contains(word) && word.startsWith(term);
    }

    public static boolean hasMatch(HashSet<String> words, String term) {
        for (String word : words) if (matches(word, term)) return true;
        return false;
    }

    /** Highlight the full matching word, preserving the original displayed text. */
    public static ArrayList<int[]> matchingRanges(String text, String query) {
        HashSet<String> terms = tokenize(query);
        String normalized = text.toLowerCase(Locale.ROOT);
        // Lowercasing can expand a character (e.g. capital dotted I). Map offsets back.
        ArrayList<Integer> starts = new ArrayList<>();
        ArrayList<Integer> ends = new ArrayList<>();
        for (int i = 0; i < text.length();) {
            int end = i + Character.charCount(text.codePointAt(i));
            int length = text.substring(i, end).toLowerCase(Locale.ROOT).length();
            for (int j = 0; j < length; j++) { starts.add(i); ends.add(end); }
            i = end;
        }
        ArrayList<int[]> ranges = new ArrayList<>();
        Matcher words = Pattern.compile("[\\p{L}\\p{N}]+").matcher(normalized);
        while (words.find()) {
            boolean matched = false;
            for (String term : terms) matched |= matches(words.group(), term);
            if (matched) {
                int start = starts.get(words.start());
                int end = ends.get(words.end() - 1);
                if (!ranges.isEmpty() && ranges.get(ranges.size() - 1)[1] >= start) {
                    ranges.get(ranges.size() - 1)[1] = end;
                } else { ranges.add(new int[]{start, end}); }
            }
        }
        return ranges;
    }
}
