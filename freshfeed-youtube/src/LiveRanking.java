import java.util.*;
import java.util.function.Predicate;

/** Local comparison over fetched candidates only; never performs I/O. */
public class LiveRanking {
    public static class Row {
        public final YouTubeClient.Item item;
        public final int score;
        final HashSet<String> title;
        Row(YouTubeClient.Item item, int score) { this.item = item; this.score = score; title = Tokenizer.tokenize(item.title); }
    }
    public static class Repost {
        public final Row hidden, winner;
        public final String reason;
        Repost(Row hidden, Row winner, double similarity) {
            this.hidden = hidden; this.winner = winner;
            reason = String.format(Locale.ROOT, "Possible repost: %.0f%% normalized title-word overlap; same numeric tokens. Kept %s. Titles alone cannot confirm a repost.",
                    similarity * 100, winner.score > hidden.score ? "the higher relevance score" : "the lower video ID on equal scores");
        }
    }
    public final ArrayList<Row> relevance = new ArrayList<>(), fresh = new ArrayList<>();
    public final ArrayList<Repost> reposts = new ArrayList<>();
    public final HashMap<String, String> reasons = new HashMap<>();
    public int repeatedIds;
    private static final Comparator<Row> ORDER = Comparator.comparingInt((Row row) -> row.score).reversed().thenComparing(row -> row.item.id);
    public LiveRanking(List<YouTubeClient.Item> input, String query, Predicate<String> watched,
            boolean hideWatched, Set<String> restored) {
        HashSet<String> seen = new HashSet<>(), terms = Tokenizer.tokenize(query);
        for (YouTubeClient.Item item : input) {
            if (!seen.add(item.id)) { repeatedIds++; continue; }
            HashSet<String> title = Tokenizer.tokenize(item.title), description = Tokenizer.tokenize(item.description);
            int score = 0;
            for (String term : terms) {
                if (Tokenizer.hasMatch(title, term)) score += 3;
                if (Tokenizer.hasMatch(description, term)) score++;
            }
            relevance.add(new Row(item, score));
        }
        relevance.sort(ORDER);
        ArrayList<Row> eligible = new ArrayList<>();
        for (Row row : relevance) {
            if (hideWatched && watched.test(row.item.id)) { reasons.put(row.item.id, "Hidden: watched by selected profile"); continue; }
            Repost flagged = null;
            if (!restored.contains(row.item.id)) for (Row winner : eligible) {
                double similarity = similarity(row.title, winner.title);
                if (similarity >= .9) { flagged = new Repost(row, winner, similarity); break; }
            }
            if (flagged != null) { reposts.add(flagged); reasons.put(row.item.id, flagged.reason); }
            else { eligible.add(row); reasons.put(row.item.id, restored.contains(row.item.id) ? "Restored by you" : "Relevance score; stable video-ID tie-break"); }
        }
        HashMap<String, Integer> channelCounts = new HashMap<>();
        // Diversity only reorders equal-score candidates: weaker matches never jump stronger ones.
        while (!eligible.isEmpty()) {
            Row best = null;
            for (Row row : eligible) {
                if (best == null || row.score > best.score || (row.score == best.score &&
                        (count(channelCounts, row) < count(channelCounts, best) ||
                        (count(channelCounts, row) == count(channelCounts, best) && row.item.id.compareTo(best.item.id) < 0)))) best = row;
            }
            fresh.add(best); eligible.remove(best);
            channelCounts.put(channel(best), count(channelCounts, best) + 1);
        }
        ArrayList<Row> plainEligible = new ArrayList<>(fresh); plainEligible.sort(ORDER);
        for (int i = 0; i < fresh.size(); i++) {
            Row row = fresh.get(i); int original = plainEligible.indexOf(row);
            if (i < original) reasons.put(row.item.id, reasons.get(row.item.id) + "; promoted for channel variety among equal scores");
            else if (i > original) reasons.put(row.item.id, reasons.get(row.item.id) + "; moved down for channel variety among equal scores");
            if (relevance.indexOf(row) > i) reasons.put(row.item.id, reasons.get(row.item.id) + "; earlier filtered results may also move this rank up");
        }
    }
    private static String channel(Row row) { return row.item.channel.trim().toLowerCase(Locale.ROOT); }
    private static int count(HashMap<String,Integer> counts, Row row) { return counts.getOrDefault(channel(row), 0); }
    private static HashSet<String> numbers(Set<String> words) {
        HashSet<String> numbers = new HashSet<>();
        for (String word : words) if (word.matches(".*[0-9].*")) numbers.add(word);
        return numbers;
    }
    private static double similarity(HashSet<String> a, HashSet<String> b) {
        if (a.size() < 5 || b.size() < 5 || !numbers(a).equals(numbers(b))) return 0;
        int common = 0; for (String word : a) if (b.contains(word)) common++;
        return (double) common / (a.size() + b.size() - common);
    }
    public static int channelsTop10(List<Row> rows) {
        HashSet<String> channels = new HashSet<>();
        for (int i = 0; i < Math.min(10, rows.size()); i++) channels.add(channel(rows.get(i)));
        return channels.size();
    }
}
