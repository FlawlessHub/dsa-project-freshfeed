import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;

/** Offline v2: actual-catalog demos plus small fixtures for filtering edge cases. */
public class OfflineChecks {
    public static void main(String[] args) throws Exception {
        ArrayList<Video> catalog = RealVideos.load(Paths.get("catalogs", "real-videos.json"));
        SearchEngine engine = new SearchEngine(catalog);
        SuggestionIndex suggestions = new SuggestionIndex(catalog);
        System.out.println("Suggestions [rec]: " + suggestions.suggest("rec"));
        System.out.println("Suggestions [recipe]: " + suggestions.suggest("recipe"));
        System.out.println("Suggestions [net]: " + suggestions.suggest("net"));
        check(suggestions.suggest("").isEmpty() && suggestions.suggest("a is are in").isEmpty(), "Empty/stop word suggestions");
        check(suggestions.suggest("rec").contains("recipe"), "Primary suggestion is supported");
        check(suggestions.suggest("rec").equals(suggestions.suggest("REC")), "Suggestion lowercasing");
        check(suggestions.suggest("rec").size() <= 5, "At most five suggestions");
        for (String phrase : suggestions.suggest("rec")) {
            boolean supported = false;
            for (Video video : catalog) supported |= video.getTitle().toLowerCase(java.util.Locale.ROOT)
                    .replaceAll("[^\\p{L}\\p{N}]+", " ").contains(phrase);
            check(supported, "Suggestion comes from title text");
        }
        WatchHistory history = new WatchHistory(2);
        SearchEngine.Recommendation run = engine.inspectIndexed("recipe", "Annie", history, false, Integer.MAX_VALUE, true);
        CategoryResults categories = new CategoryResults(run.results);
        check(run.truncated == 0 && run.results.size() > 10, "All matches accessible, no search cap");
        System.out.println("RECIPE: " + run.matching + " matches, " + run.results.size() + " eligible results");
        for (String label : categories.choices()) {
            System.out.println("  " + label + ": " + categories.count(label));
            check(categories.count(label) == categories.select(label).size(), "Counts cover entire eligible set");
            check(new AlgorithmComparison(engine, "recipe", "Annie", history, false, Integer.MAX_VALUE, true, label).identical,
                    "Category comparison agreement");
        }
        for (String label : new String[]{"Food & Cooking / Desserts & Baking", "Food & Cooking / Meals & Snacks"}) {
            check(categories.count(label) >= 10, "Useful recipe subcategory: " + label);
            boolean beyondTen = false;
            for (SearchResult result : categories.select(label))
                beyondTen |= run.results.indexOf(result) >= 10;
            check(beyondTen, "Category reveals results beyond former limit");
        }
        ArrayList<SearchResult> before = categories.select(CategoryResults.ALL);
        Video watched = categories.select("Food & Cooking / Desserts & Baking").get(0).getVideo();
        engine.markWatched("Annie", watched.getId(), history);
        CategoryResults after = new CategoryResults(engine.inspectIndexed("recipe", "Annie", history, false, Integer.MAX_VALUE).results);
        check(after.count(CategoryResults.ALL) == before.size() - 1, "Counts exclude watched group");
        check(categories.select(CategoryResults.ALL).size() == before.size(), "Category selection uses immutable query snapshot");
        check(engine.inspectIndexed("recipe", "Annie", history, true, Integer.MAX_VALUE).results.size() == before.size(), "Include watched preserved");
        SearchEngine.Recommendation browse = engine.browse("Annie", history, false);
        check(browse.results.size() == catalog.size() - 1 && browse.truncated == 0, "Browse uncapped and watched filtered");
        CategoryResults browseCategories = new CategoryResults(browse.results);
        System.out.println("BROWSE counts with empty history:");
        CategoryResults all = new CategoryResults(engine.browse("Mel", history, false).results);
        for (String label : all.choices()) System.out.println("  " + label + ": " + all.count(label));
        check(browseCategories.count("Food & Cooking") == all.count("Food & Cooking") - 1, "Browse uses same tags");
        check(history.getEntryCount("Annie") == 1 && history.getEntryCount("Mel") == 0, "Browsing/selecting never watches");
        for (boolean mode : new boolean[]{false,true}) {
            for (String query : new String[]{"recipe", "hash", "elastic", "network", "a is are in", "zzzzunmatched"}) {
                check(new AlgorithmComparison(engine, query, "Annie", history, false, Integer.MAX_VALUE, mode).identical,
                        "Both modes and full rankings agree");
            }
        }
        fixtures();
        dismissalChecks();
        System.out.println("All offline suggestions, categories, uncapped search/browse and history checks passed.");
    }

    private static void dismissalChecks() throws Exception {
        ArrayList<Video> videos = new ArrayList<>();
        videos.add(new Video(1, "First upload", "", "seed"));
        videos.add(new Video(2, "Orchid care", "", "seed"));
        videos.add(new Video(3, "Orchid watering", "", "flowers"));
        videos.add(new Video(4, "Watering replay", "", "flowers"));
        SearchEngine engine = new SearchEngine(videos);
        LocalStore.State state = new LocalStore.State();
        engine.markWatched("Annie", 2, state.history);
        SearchEngine.HomeCard first = engine.homeRecommendations("Annie", state.history).cards.get(0);
        // Two distinct titles with the seed word are sufficient for the small-catalog threshold.
        check(first.reason.equals("Because you watched Orchid care"), "Reason names actual watched upload");
        state.dismissed("Annie").add("flowers");
        java.nio.file.Path file = java.nio.file.Files.createTempFile(Paths.get("out"), "dismissal-", ".properties");
        try {
            LocalStore store = new LocalStore(file);
            store.save(state);
            state = store.load();
            check(state.dismissed("Annie").contains("flowers") && state.dismissed("Mel").isEmpty(), "Profile-specific reload");
            check(engine.homeRecommendations("Annie", state.history, state.dismissed("Annie")).cards.isEmpty(),
                    "Neither upload can appear in related or Explore");
            System.out.println("Home fixture: " + first.video.getTitle() + " excluded; no eligible replacement.");
            state.dismissed("Annie").clear();
            store.save(state);
            state = store.load();
            check(engine.homeRecommendations("Annie", state.history, state.dismissed("Annie")).cards.get(0).video.getId()
                    == first.video.getId(), "Clearing restores original card after restart");
        } finally { java.nio.file.Files.deleteIfExists(file); }
        check(new SearchEngine(new ArrayList<>()).homeRecommendations("Mel", state.history).cards.isEmpty(), "Empty catalog");
    }

    private static void fixtures() {
        ArrayList<Video> videos = new ArrayList<>();
        for (int id = 1; id <= 18; id++) {
            String tag = id <= 12 ? "A" : "B";
            videos.add(new Video(id, "Recipe lesson " + id, "", "recipe", id == 2 ? "g1" : "g" + id,
                    new ArrayList<Video.Caption>(), "", "", new ArrayList<>(Arrays.asList(tag, "Parent"))));
        }
        SearchEngine engine = new SearchEngine(videos);
        WatchHistory history = new WatchHistory(3);
        SearchEngine.Recommendation result = engine.inspectIndexed("recipe", "Annie", history, false, Integer.MAX_VALUE);
        CategoryResults categories = new CategoryResults(result.results);
        check(result.reposts.size() == 1 && result.reposts.get(0).hidden.getVideo().getId() == 2, "Repost decision retained");
        check(categories.count("A") == 11 && categories.count("B") == 6 && categories.count("Parent") == 17, "Counts after repost filtering");
        check(categories.select("B").get(0).getVideo().getId() == 13, "Filter retains rank beyond old top ten");
        check(categories.select("missing").isEmpty(), "Unknown category empty");
        engine.markWatched("Annie", 1, history);
        check(engine.browse("Annie", history, false).results.size() == 16, "Browse excludes both watched uploads");
        HashSet<String> groups = new HashSet<>();
        for (SearchEngine.HomeCard card : engine.homeRecommendations("Annie", history).cards)
            check(groups.add(card.video.getContentGroupId()) && !history.isRecentlyWatched("Annie", card.video.getContentGroupId()), "Home keeps independent five limit/filter");
        ArrayList<Video> phrases = new ArrayList<>();
        phrases.add(new Video(1, "Computer Networks", "", "one"));
        phrases.add(new Video(2, "Network Security", "", "two"));
        ArrayList<String> suggested = new SuggestionIndex(phrases).suggest("net");
        check(suggested.contains("computer networks") && suggested.contains("network security"), "Binary prefix supports inner word boundary");
        check(new SuggestionIndex(phrases).suggest("work").isEmpty(), "Suggestion prefix does not match inside words");
    }
    private static void check(boolean passed, String message) {
        if (!passed) throw new AssertionError(message);
    }
}
