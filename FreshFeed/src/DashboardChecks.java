import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;

/** Checks persistence, highlight boundaries, and the comparison snapshot without opening Swing. */
public class DashboardChecks {
    public static void main(String[] args) throws Exception {
        SearchEngine engine = new SearchEngine(SearchFixtures.load());
        Path directory = Files.createTempDirectory("freshfeed-checks-");
        Path file = directory.resolve("state.properties");
        try {
            LocalStore store = new LocalStore(file);
            LocalStore.State state = store.load();
            check(state.dark && state.history.getEntryCount("Annie") == 0, "First-run defaults");
            state.dark = false; state.resultsLimit = 3; state.includeWatched = true;
            engine.markWatched("Annie", 1, state.history);
            engine.markWatched("Annie", 2, state.history);
            state.history.markWatched("Mel", "unicode-group", "Cricket: \u00e9lan = six\nsecond line");
            store.save(state);
            LocalStore.State loaded = store.load();
            check(!loaded.dark && loaded.resultsLimit == 3 && loaded.includeWatched, "Preference round trip");
            check(loaded.history.getEntries("Annie").equals(state.history.getEntries("Annie")), "Queue order round trip");
            check(loaded.history.getTitles("Annie").get(1).equals("Cricket six replay"), "Actual upload title retained");
            check(loaded.history.getTitles("Mel").equals(state.history.getTitles("Mel")), "Unicode and newlines retained");
            engine.markWatched("Annie", 4, loaded.history);
            check(loaded.history.isRecentlyWatched("Annie", "match-a-over-19-six"), "Repeated group stays blocked after reload");
            store.save(loaded); loaded = store.load();
            engine.markWatched("Annie", 5, loaded.history);
            check(!loaded.history.isRecentlyWatched("Annie", "match-a-over-19-six"), "Final repeat expires after reload");
            loaded.history.resizeWindow(1); store.save(loaded); loaded = store.load();
            check(loaded.history.getWindowSize() == 1 && loaded.history.getTitles("Annie").get(0).equals("Captain interview"), "Resize persists");
            loaded.history.clearUser("Annie"); store.save(loaded); loaded = store.load();
            check(loaded.history.getEntryCount("Annie") == 0 && loaded.history.getEntryCount("Mel") == 1, "Clear is per user and persists");
            loaded.history.resizeWindow(0); store.save(loaded); loaded = store.load();
            check(loaded.history.getEntryCount("Mel") == 0 && loaded.history.getWindowSize() == 0, "Zero window persists");
            Files.write(file, "version=broken\n".getBytes(StandardCharsets.UTF_8));
            boolean rejected = false;
            try { store.load(); } catch (java.io.IOException expected) { rejected = true; }
            check(rejected && new String(Files.readAllBytes(file), StandardCharsets.UTF_8).equals("version=broken\n"), "Corrupt file is preserved");
        } finally { Files.deleteIfExists(file); Files.deleteIfExists(directory); }

        ArrayList<int[]> ranges = Tokenizer.matchingRanges("SIX, sixes; cricket!", "six SIX crick");
        check(ranges.size() == 3 && ranges.get(0)[0] == 0 && ranges.get(0)[1] == 3
                && ranges.get(1)[0] == 5 && ranges.get(1)[1] == 10
                && ranges.get(2)[0] == 12 && ranges.get(2)[1] == 19, "Prefix highlights and repeated query words");
        check(Tokenizer.matchingRanges("CAF\u00c9 cricket", "caf\u00e9").get(0)[1] == 4, "Unicode case folding");
        check(Tokenizer.matchingRanges("\u0130STAN", "i").get(0)[1] == 1, "Expanded lowercase offsets");
        check(Tokenizer.matchingRanges("SIX", "!? ").isEmpty(), "Empty-token query highlights nothing");
        check(MatchText.escape("<six & seven>").equals("&lt;six &amp; seven&gt;"), "HTML escaping");
        check(MatchText.timedUrl("https://www.youtube.com/watch?v=abc&t=1s&list=A%26B&t=9#part", 129.999)
                .equals("https://www.youtube.com/watch?v=abc&list=A%26B&t=129s#part"), "Replace timestamps and preserve URL parameters");
        check(MatchText.timedUrl("https://youtu.be/abc", 0.9).equals("https://youtu.be/abc?t=0s"), "Timestamp without existing query");
        ArrayList<Video.Caption> captions = new ArrayList<>();
        captions.add(new Video.Caption(140.2, 145, "elastic later"));
        captions.add(new Video.Caption(129.4, 130.92, "elastic earlier"));
        Video timed = new Video(99, "Sewing lesson", "", "", "sewing", captions, "abc", "https://www.youtube.com/watch?v=abc");
        String sourceLink = MatchText.sourceLink(timed, "elas", true);
        check(sourceLink.contains("t=129s") && sourceLink.contains("Watch from 02:09 on YouTube"), "Earliest current prefix match");
        check(MatchText.captionLink(timed, captions.get(0)).contains("t=140s"), "Each caption gets its own timestamp");
        check(MatchText.sourceLink(timed, "sewing elas", true).contains("Open source video on YouTube"), "Title and transcript match keeps regular link");
        check(!MatchText.sourceLink(timed, "elas", false).contains("t=129s"), "Title-only mode keeps regular link");
        check(!MatchText.sourceLink(timed, "missing", true).contains("t=129s"), "Query changes do not reuse old timestamps");
        Video untimed = new Video(100, "Sewing lesson", "", "elastic", "sewing",
                new ArrayList<Video.Caption>(), "abc", "https://www.youtube.com/watch?v=abc");
        check(MatchText.sourceLink(untimed, "elastic", true).contains("Open source video on YouTube"), "Untimed matches keep regular link");
        String longText = new String(new char[160]).replace('\0', 'x') + " cricket six at the end.";
        check(MatchText.excerpt(longText, "six").contains("six"), "Excerpt includes matching word");
        WatchHistory history = new WatchHistory(2);
        engine.markWatched("Annie", 1, history);
        WatchHistory snapshot = history.copy(); history.clearUser("Annie");
        AlgorithmComparison measured = new AlgorithmComparison(engine, "cricket six", "Annie", snapshot, false, 3);
        check(measured.identical && measured.indexed.get(0).getVideo().getId() == 4, "Comparison uses frozen history and final ordering");
        check(snapshot.getEntryCount("Annie") == 1, "Comparison does not mark watches");
        check(engine.getCatalogSize() == 7 && engine.getIndexBuildNanos() >= 0, "Index metadata");
        DashboardSearch search = new DashboardSearch(engine, "cricket six", "Annie", history, false, 2);
        check(search.matching == 6 && search.duplicates == 1 && search.truncated == 3, "Separate duplicate and top-K counts");
        check(DashboardSearch.matchSource(SearchFixtures.load().get(2), "cricket six").equals("Transcript"), "Transcript-only badge");
        System.out.println("All dashboard, persistence, and comparison checks passed.");
    }

    private static void check(boolean condition, String message) {
        if (!condition) throw new IllegalStateException(message);
    }
}

