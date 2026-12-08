import java.util.*;

/** Small title-keyword heuristic; it is not YouTube's personal recommendation feed. */
public class FreshFeedPicks {
    private static final Set<String> GENERIC = new HashSet<>(Arrays.asList(
            "how", "what", "why", "this", "that", "your", "you", "our", "my", "new", "best",
            "video", "videos", "watch", "official", "shorts", "short", "full", "episode",
            "part", "easy", "simple", "learn", "tutorial", "guide", "today", "can", "will"));
    public static class Topic {
        final String title, query;
        final ArrayList<String> words;
        Topic(String title, ArrayList<String> words) {
            this.title = title; this.words = words; query = String.join(" ", words);
        }
    }
    public static class Pick {
        final YouTubeClient.Item video;
        final String reason;
        final int score;
        Pick(YouTubeClient.Item video, String reason, int score) {
            this.video = video; this.reason = reason; this.score = score;
        }
    }
    public static ArrayList<Topic> topics(ArrayList<LiveWatchHistory.Entry> history) {
        ArrayList<Topic> topics = new ArrayList<>();
        HashSet<String> queries = new HashSet<>();
        // Inspect the last five explicit watches, newest first; query at most three topics.
        for (int i = history.size() - 1; i >= Math.max(0, history.size() - 5) && topics.size() < 3; i--) {
            LiveWatchHistory.Entry entry = history.get(i);
            ArrayList<String> words = new ArrayList<>();
            for (String word : entry.title.toLowerCase(Locale.ROOT).split("[^\\p{L}\\p{N}]+")) {
                if (word.length() >= 3 && word.matches(".*\\p{L}.*") && !GENERIC.contains(word)
                        && !Tokenizer.tokenize(word).isEmpty() && !words.contains(word)) words.add(word);
                if (words.size() == 4) break;
            }
            Topic topic = new Topic(entry.title, words);
            if (!words.isEmpty() && queries.add(topic.query)) topics.add(topic);
        }
        return topics;
    }
    public static ArrayList<Pick> rank(ArrayList<YouTubeClient.Item> candidates,
            ArrayList<LiveWatchHistory.Entry> history, ArrayList<Topic> topics, Set<String> dismissed) {
        HashSet<String> excluded = new HashSet<>(dismissed), seen = new HashSet<>();
        for (LiveWatchHistory.Entry entry : history) excluded.add(entry.id);
        ArrayList<Pick> remaining = new ArrayList<>();
        for (YouTubeClient.Item item : candidates) {
            if (excluded.contains(item.id) || !seen.add(item.id)) continue;
            HashSet<String> titleWords = Tokenizer.tokenize(item.title);
            int total = 0, strongest = 0; String source = "";
            for (int i = 0; i < topics.size(); i++) {
                Topic topic = topics.get(i); int overlap = 0;
                for (String word : topic.words) if (titleWords.contains(word)) overlap++;
                int score = overlap * (topics.size() - i);
                total += score;
                if (score > strongest) { strongest = score; source = topic.title; }
            }
            if (total > 0) remaining.add(new Pick(item, "Related to " + source, total));
        }
        ArrayList<Pick> picks = new ArrayList<>();
        HashMap<String, Integer> channels = new HashMap<>();
        // Greedy ranking discounts channels already selected; score ties use video ID.
        while (!remaining.isEmpty() && picks.size() < 5) {
            Pick best = null; double bestScore = -1;
            for (Pick pick : remaining) {
                String channel = pick.video.channel.trim().toLowerCase(Locale.ROOT);
                double adjusted = (double) pick.score / (1 + channels.getOrDefault(channel, 0));
                if (best == null || adjusted > bestScore || (adjusted == bestScore
                        && pick.video.id.compareTo(best.video.id) < 0)) { best = pick; bestScore = adjusted; }
            }
            picks.add(best); remaining.remove(best);
            String channel = best.video.channel.trim().toLowerCase(Locale.ROOT);
            channels.put(channel, channels.getOrDefault(channel, 0) + 1);
        }
        return picks;
    }
}
