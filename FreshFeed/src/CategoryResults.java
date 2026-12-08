import java.util.ArrayList;
import java.util.HashMap;
import java.util.Collections;

/** One ranked eligible snapshot: count once, then select categories without another search. */
public class CategoryResults {
    public static final String ALL = "All";
    private final ArrayList<SearchResult> ranked;
    private final HashMap<String, Integer> counts = new HashMap<>();

    public CategoryResults(ArrayList<SearchResult> results) {
        ranked = new ArrayList<>(results);
        counts.put(ALL, ranked.size());
        for (SearchResult result : ranked) {
            for (String category : result.getVideo().getCategories()) {
                counts.put(category, counts.getOrDefault(category, 0) + 1);
            }
        }
    }
    public int count(String category) { return counts.getOrDefault(category, 0); }
    public ArrayList<String> choices() {
        ArrayList<String> labels = new ArrayList<>(counts.keySet());
        labels.remove(ALL); Collections.sort(labels); labels.add(0, ALL);
        return labels;
    }
    public ArrayList<SearchResult> select(String category) {
        ArrayList<SearchResult> selected = new ArrayList<>();
        for (SearchResult result : ranked) {
            if (accepts(result.getVideo(), category)) selected.add(result);
        }
        return selected;
    }
    public static boolean accepts(Video video, String category) {
        return ALL.equals(category) || video.getCategories().contains(category);
    }
}
