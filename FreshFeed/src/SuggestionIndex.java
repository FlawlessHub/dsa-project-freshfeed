import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Locale;

/** Catalog title phrases, built once. Sorted word-boundary suffixes support binary prefix lookup. */
public class SuggestionIndex {
    private static class Entry {
        final String key, phrase;
        Entry(String key, String phrase) { this.key = key; this.phrase = phrase; }
    }
    private final ArrayList<Entry> sorted = new ArrayList<>();
    private final HashMap<String, Integer> support = new HashMap<>();

    public SuggestionIndex(ArrayList<Video> videos) {
        for (Video video : videos) {
            String[] words = normalize(video.getTitle()).split(" ");
            HashSet<String> inTitle = new HashSet<>();
            for (int i = 0; i < words.length; i++) {
                if (!meaningful(words[i])) continue;
                String phrase = "";
                for (int j = i; j < Math.min(words.length, i + 3); j++) {
                    phrase += (j == i ? "" : " ") + words[j];
                    if (meaningful(words[j])) inTitle.add(phrase);
                }
            }
            for (String phrase : inTitle) support.put(phrase, support.getOrDefault(phrase, 0) + 1);
        }
        for (String phrase : support.keySet()) {
            // Index each word boundary, so 'net' can find 'computer networks' when present.
            sorted.add(new Entry(phrase, phrase));
            for (int i = 0; i < phrase.length(); i++) {
                if (phrase.charAt(i) == ' ') sorted.add(new Entry(phrase.substring(i + 1), phrase));
            }
        }
        sorted.sort((a, b) -> {
            int order = a.key.compareTo(b.key);
            return order != 0 ? order : a.phrase.compareTo(b.phrase);
        });
    }

    private static boolean meaningful(String word) {
        return word.length() >= 3 && Character.isLetter(word.charAt(0))
                && !Tokenizer.tokenize(word).isEmpty();
    }
    private static String normalize(String text) {
        return text.toLowerCase(Locale.ROOT).replaceAll("[^\\p{L}\\p{N}]+", " ").trim();
    }
    public ArrayList<String> suggest(String typed) {
        String prefix = normalize(typed);
        ArrayList<String> answer = new ArrayList<>();
        if (prefix.isEmpty() || Tokenizer.tokenize(prefix).isEmpty()) return answer;
        int low = 0, high = sorted.size();
        while (low < high) {
            int mid = low + (high - low) / 2;
            if (sorted.get(mid).key.compareTo(prefix) < 0) low = mid + 1;
            else high = mid;
        }
        HashSet<String> seen = new HashSet<>();
        for (int i = low; i < sorted.size() && sorted.get(i).key.startsWith(prefix); i++) {
            String phrase = sorted.get(i).phrase;
            if (!seen.add(phrase)) continue;
            // Keep only the best five: more supporting titles first, then alphabetical.
            answer.add(phrase);
            Collections.sort(answer, (a, b) -> {
                int count = Integer.compare(support.get(b), support.get(a));
                return count != 0 ? count : a.compareTo(b);
            });
            if (answer.size() > 5) answer.remove(5);
        }
        return answer;
    }
}
