import java.util.*;

/** Editorial query shortcuts only: no video records or API responses are stored here. */
public class FreshFeedTopics {
    public static class Topic {
        public final String name;
        public final List<String> queries;
        Topic(String name, String... queries) { this.name = name; this.queries = Collections.unmodifiableList(Arrays.asList(queries)); }
        public String toString() { return name; }
    }
    public static final List<Topic> ALL = Collections.unmodifiableList(Arrays.asList(
        new Topic("Programming & DSA", "hash tables", "binary trees", "Java collections", "sorting algorithms"),
        new Topic("Computer Networks & Internet", "computer networks", "TCP vs UDP", "DNS explained", "network subnetting"),
        new Topic("Cybersecurity", "network security", "phishing prevention", "ethical hacking basics", "password security"),
        new Topic("AI & Emerging Technology", "machine learning basics", "generative AI explained", "robotics for beginners", "quantum computing explained"),
        new Topic("Study & Productivity", "active recall study", "time management for students", "Pomodoro technique", "note taking methods"),
        new Topic("Science & Engineering", "physics experiments", "electronic circuits basics", "mechanical engineering basics", "space exploration"),
        new Topic("Food & Cooking", "quick dinner recipes", "cake baking", "easy snacks", "vegetarian meal prep"),
        new Topic("Travel & Culture", "budget travel tips", "Japanese culture", "Indian heritage sites", "travel photography"),
        new Topic("Sports & Fitness", "cricket batting technique", "beginner strength training", "football skills", "stretching exercises"),
        new Topic("Arts, Crafts & DIY", "beginner crochet", "paper crafts", "watercolor basics", "DIY home decor")
    ));
    /** Case-insensitive word-start phrase matching, sorted and limited to five suggestions. */
    public static ArrayList<String> suggest(String input) {
        String text = input.trim().toLowerCase(Locale.ROOT).replaceAll("\\s+", " ");
        TreeSet<String> matches = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
        if (!text.isEmpty()) for (Topic topic : ALL) for (String query : topic.queries) {
            String lower = query.toLowerCase(Locale.ROOT);
            if (lower.startsWith(text) || lower.contains(" " + text)) matches.add(query);
        }
        ArrayList<String> result = new ArrayList<>();
        for (String match : matches) { result.add(match); if (result.size() == 5) break; }
        return result;
    }
}
