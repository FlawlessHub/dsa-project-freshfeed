import java.util.ArrayList;
import java.util.HashSet;

/** Stage 2 checks use explicit failures, so no -ea flag or framework is needed. */
public class RecommendationChecks {
    public static void main(String[] args) {
        SearchChecks.run(new SearchEngine(SearchFixtures.load()));
        run();
        System.out.println("All Stage 1 and Stage 2 correctness checks passed.");
    }

    public static void run() {
        SearchEngine engine = new SearchEngine(SearchFixtures.load());
        WatchHistory history = new WatchHistory(2);
        expect(engine, history, "alice", false, 10, "cricket six",
                new int[]{1, 4, 3, 7, 5}, new int[]{8, 5, 2, 3, 1});
        expect(engine, history, "alice", false, 2, "cricket six",
                new int[]{1, 4}, new int[]{8, 5});
        expect(engine, history, "alice", false, 0, "cricket six", new int[]{}, new int[]{});
        check(history.getEntryCount("alice") == 0, "Searching must not change history");
        // The highest-scoring upload wins even when its ID is larger.
        expect(engine, history, "alice", false, 10, "replay six",
                new int[]{2, 7, 3, 4}, new int[]{7, 3, 1, 1});
        engine.markWatched("alice", 1, history);
        expect(engine, history, "alice", false, 10, "cricket six",
                new int[]{4, 3, 7, 5}, new int[]{5, 2, 3, 1});
        expect(engine, history, "alice", true, 10, "cricket six",
                new int[]{1, 4, 3, 7, 5}, new int[]{8, 5, 2, 3, 1});
        expect(engine, history, "bob", false, 1, "cricket six", new int[]{1}, new int[]{8});
        expect(engine, history, "alice", false, 10, "replay", new int[]{}, new int[]{});
        for (String query : new String[]{"", "!?", "unknownword"}) {
            expect(engine, history, "alice", false, 10, query, new int[]{}, new int[]{});
        }
        expect(new SearchEngine(new ArrayList<Video>()), history, "alice", false, 10,
                "cricket", new int[]{}, new int[]{});

        // Watches of IDs 1 and 2 count separately, but refer to the same content group.
        engine.markWatched("alice", 2, history);
        engine.markWatched("alice", 4, history); // Removes only the first occurrence.
        check(history.getEntryCount("alice") == 2, "W limits entries, not distinct groups");
        expect(engine, history, "alice", false, 10, "cricket six",
                new int[]{3, 7, 5}, new int[]{2, 3, 1});
        engine.markWatched("alice", 5, history); // Last occurrence of shared group expires.
        expect(engine, history, "alice", false, 10, "cricket six",
                new int[]{1, 3, 7}, new int[]{8, 2, 3});
        engine.markWatched("bob", 6, history);
        history.clearUser("alice");
        expect(engine, history, "alice", false, 10, "cricket six",
                new int[]{1, 4, 3, 7, 5}, new int[]{8, 5, 2, 3, 1});
        expect(engine, history, "bob", false, 10, "football", new int[]{}, new int[]{});
        history.clearUser("missing");

        history.resizeWindow(3);
        engine.markWatched("alice", 1, history);
        engine.markWatched("alice", 2, history);
        engine.markWatched("alice", 4, history);
        engine.markWatched("bob", 5, history);
        history.resizeWindow(2); // One repeated occurrence remains.
        expect(engine, history, "alice", false, 10, "cricket six",
                new int[]{3, 7, 5}, new int[]{2, 3, 1});
        history.resizeWindow(1); // Only Alice's tutorial and Bob's interview remain.
        expect(engine, history, "alice", false, 10, "cricket six",
                new int[]{1, 3, 7, 5}, new int[]{8, 2, 3, 1});
        expect(engine, history, "bob", false, 10, "football", new int[]{6}, new int[]{4});
        expect(engine, history, "bob", false, 10, "interview", new int[]{}, new int[]{});
        history.resizeWindow(4);
        check(history.getEntryCount("alice") == 1, "Growing must not restore expired entries");
        engine.markWatched("alice", 1, history);
        engine.markWatched("alice", 5, history);
        check(history.getEntryCount("alice") == 3, "Growing must allow additional entries");
        verifyAllQueries(engine, history);
        history.resizeWindow(0);
        engine.markWatched("alice", 1, history);
        check(history.getEntryCount("alice") == 0 && history.getEntryCount("bob") == 0,
                "W=0 must clear every user and retain no watches");
        expect(engine, history, "alice", false, 1, "cricket six", new int[]{1}, new int[]{8});
        history.resizeWindow(2);
        engine.markWatched("alice", 1, history);
        expect(engine, history, "alice", false, 1, "cricket six", new int[]{4}, new int[]{5});
        rejects(() -> history.resizeWindow(-1));
        check(history.getWindowSize() == 2 && history.getEntryCount("alice") == 1,
                "Invalid resize must not change history");
        rejects(() -> new WatchHistory(-1));
        rejects(() -> engine.recommendBaseline("six", "alice", history, false, -1));
        rejects(() -> engine.recommendIndexed("six", "alice", history, false, -1));
        rejects(() -> engine.markWatched("alice", 999, history));
        check(history.getEntryCount("alice") == 1, "Invalid video must not change history");
    }

    private static void verifyAllQueries(SearchEngine engine, WatchHistory history) {
        HashSet<String> words = new HashSet<>();
        words.add("unknownword");
        for (Video video : SearchFixtures.load()) {
            words.addAll(Tokenizer.tokenize(video.getTitle()));
            words.addAll(Tokenizer.tokenize(video.getTranscript()));
        }
        for (String first : words) {
            for (String second : words) {
                for (String user : new String[]{"alice", "bob", "new-user"}) {
                    for (boolean show : new boolean[]{false, true}) {
                        for (int k : new int[]{0, 1, 3, 20}) {
                            String query = first + " " + second + " " + first;
                            same(engine.recommendBaseline(query, user, history, show, k),
                                    engine.recommendIndexed(query, user, history, show, k));
                        }
                    }
                }
            }
        }
    }

    private static void expect(SearchEngine engine, WatchHistory history, String user,
            boolean show, int k, String query, int[] ids, int[] scores) {
        ArrayList<SearchResult> baseline = engine.recommendBaseline(query, user, history, show, k);
        same(baseline, engine.recommendIndexed(query, user, history, show, k));
        check(baseline.size() == ids.length, "Unexpected result count for " + query);
        for (int i = 0; i < ids.length; i++) {
            check(baseline.get(i).getVideo().getId() == ids[i] && baseline.get(i).getScore() == scores[i],
                    "Unexpected ID/score at position " + i + " for " + query);
        }
    }

    private static void same(ArrayList<SearchResult> a, ArrayList<SearchResult> b) {
        check(a.size() == b.size(), "Search methods disagree on result count");
        for (int i = 0; i < a.size(); i++) {
            check(a.get(i).getVideo().getId() == b.get(i).getVideo().getId()
                    && a.get(i).getScore() == b.get(i).getScore(), "Search methods disagree on ID/score");
        }
    }

    private static void rejects(Runnable action) {
        boolean rejected = false;
        try { action.run(); }
        catch (IllegalArgumentException exception) { rejected = true; }
        check(rejected, "Expected IllegalArgumentException");
    }

    private static void check(boolean condition, String message) {
        if (!condition) { throw new IllegalStateException(message); }
    }
}

