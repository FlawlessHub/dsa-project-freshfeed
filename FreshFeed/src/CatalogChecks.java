import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;

/** Checks for the expanded teaching catalog, recommendations, and storage. */
public class CatalogChecks {
    public static void main(String[] args) throws Exception {
        ArrayList<Video> videos = SampleVideos.load();
        check(videos.size() == 40, "Catalog must contain 40 videos");
        HashMap<String, Video> groups = new HashMap<>();
        HashSet<String> vocabulary = new HashSet<>();
        int reposts = 0, shortest = 1000, longest = 0;
        for (Video video : videos) {
            int words = video.getTranscript().trim().split("\\s+").length;
            check(words >= 50 && words <= 100, "Transcript length for #" + video.getId() + ": " + words);
            shortest = Math.min(shortest, words); longest = Math.max(longest, words);
            int sentences = video.getDescription().split("[.!?]+").length;
            check(sentences >= 1 && sentences <= 2 && !video.getDescription().isEmpty(), "Description for #" + video.getId());
            Video original = groups.put(video.getContentGroupId(), video);
            if (original != null) {
                reposts++;
                check(original.getTranscript().equals(video.getTranscript()), "A repost must contain the same lesson/moment");
            }
            vocabulary.addAll(Tokenizer.tokenize(video.getTitle()));
            vocabulary.addAll(Tokenizer.tokenize(video.getTranscript()));
        }
        check(reposts == 4, "Four genuine repost pairs");
        Video direct = videos.get(7), indirect = videos.get(8);
        check(direct.getTitle().equals("Learn Hashing in Java"), "Direct title");
        check(indirect.getTitle().equals("Stop Checking Every Item"), "Indirect title");
        check(!Tokenizer.tokenize(indirect.getTitle()).contains("hashing")
                && !Tokenizer.tokenize(indirect.getDescription()).contains("hashing"), "No hashing in indirect title/description");
        check(!direct.getContentGroupId().equals(indirect.getContentGroupId()), "Distinct lessons have distinct groups");
        check(DashboardSearch.matchSource(indirect, "hashing").equals("Transcript"), "Transcript match badge");
        SearchEngine engine = new SearchEngine(videos);
        WatchHistory history = new WatchHistory(2);
        ArrayList<SearchResult> raw = engine.searchIndexed("HASHING hashing");
        check(raw.size() == 3 && raw.get(0).getVideo().getId() == 8
                && raw.get(1).getVideo().getId() == 18 && raw.get(2).getVideo().getId() == 9, "Hashing raw ordering");
        check(raw.get(0).getScore() == 4 && raw.get(2).getScore() == 1, "Title and transcript scores");
        DashboardSearch screen = new DashboardSearch(engine, "hashing", "Annie", history, false, 10);
        check(screen.results.size() == 2 && screen.results.get(0).getVideo().getId() == 8
                && screen.results.get(1).getVideo().getId() == 9 && screen.duplicates == 1, "Hashing final results");
        engine.markWatched("Annie", 8, history);
        check(screen.reposts.get(0).hidden.getVideo().getId() == 18
                && screen.reposts.get(0).winner.getVideo().getId() == 8
                && screen.reposts.get(0).reason().contains("lower video ID"), "Actual tied repost pair");
        AlgorithmComparison comparison = new AlgorithmComparison(engine, "hashing", "Mel", history, false, 10);
        check(comparison.identical && comparison.recordsChecked == videos.size()
                && comparison.indexedCandidates == 3 && comparison.indexed.size() == 2
                && comparison.indexedWords == vocabulary.size(), "Measured comparison counts");
        DashboardSearch limited = new DashboardSearch(engine, "hashing", "Mel", history, false, 1);
        check(limited.reposts.size() == 1 && limited.truncated == 1, "Reposts separate from result limit");
        ArrayList<Video> triple = new ArrayList<>();
        triple.add(new Video(1, "First", "word", "group"));
        triple.add(new Video(2, "word", "word", "group"));
        triple.add(new Video(3, "Third", "word", "group"));
        DashboardSearch three = new DashboardSearch(new SearchEngine(triple), "word", "Mel", history, false, 10);
        for (SearchEngine.Repost pair : three.reposts) check(pair.winner.getVideo().getId() == 2
                && pair.reason().contains("higher score"), "Every loser uses the final higher-score winner");
        screen = new DashboardSearch(engine, "hashing", "Annie", history, false, 10);
        check(screen.watched == 2 && screen.duplicates == 0 && screen.results.size() == 1
                && screen.results.get(0).getVideo().getId() == 9, "History precedes grouping");
        screen = new DashboardSearch(engine, "hashing", "Annie", history, true, 10);
        check(screen.watched == 0 && screen.duplicates == 1 && screen.results.size() == 2, "Include watched retains grouping");

        // Both search paths still agree on every word in the enlarged catalog.
        for (String word : vocabulary) same(engine.searchBaseline(word), engine.searchIndexed(word));
        for (int window : new int[]{0, 1, 2, 4}) {
            WatchHistory watches = new WatchHistory(window);
            engine.markWatched("Annie", 8, watches); engine.markWatched("Annie", 18, watches);
            engine.markWatched("Annie", 20, watches); engine.markWatched("Mel", 27, watches);
            WatchHistory before = watches.copy();
            for (String profile : LocalStore.profiles()) {
                for (boolean include : new boolean[]{false, true}) {
                    for (int limit : new int[]{0, 1, 10, 100}) {
                        for (String query : new String[]{"hashing", "cricket six", "pasta", "phishing", "java keys", "", "unknownword"}) {
                            DashboardSearch result = new DashboardSearch(engine, query, profile, watches, include, limit);
                            same(result.results, engine.recommendIndexed(query, profile, watches, include, limit));
                            same(result.results, engine.recommendBaseline(query, profile, watches, include, limit));
                        }
                    }
                }
            }
            for (String profile : LocalStore.profiles()) {
                check(before.getEntries(profile).equals(watches.getEntries(profile))
                        && before.getTitles(profile).equals(watches.getTitles(profile)), "Searching must leave history unchanged");
            }
        }
        ArrayList<Video> descriptionOnly = new ArrayList<>();
        descriptionOnly.add(new Video(99, "A title", "hashing", "Other words", "description-test"));
        check(new SearchEngine(descriptionOnly).searchIndexed("hashing").isEmpty(), "Description does not change scoring");
        for (String query : new String[]{"hash", "hashing", "a is are in"}) {
            DashboardSearch demo = new DashboardSearch(engine, query, "Rasna", new WatchHistory(2), false, 10);
            same(demo.results, engine.recommendBaseline(query, "Rasna", new WatchHistory(2), false, 10));
            System.out.print("Query [" + query + "]: ");
            for (SearchResult result : demo.results)
                System.out.print("#" + result.getVideo().getId() + " " + result.getVideo().getTitle()
                        + " (score " + result.getScore() + ") ");
            System.out.println("; hidden reposts=" + demo.duplicates);
        }
        for (String word : vocabulary) {
            for (int length = 1; length <= word.length(); length++)
                same(engine.searchBaseline(word.substring(0, length)), engine.searchIndexed(word.substring(0, length)));
        }
        ArrayList<Video.Caption> captions = new ArrayList<>();
        captions.add(new Video.Caption(30, 35, "HashMap buckets"));
        captions.add(new Video.Caption(18, 22, "Hashing works"));
        ArrayList<Video> timedVideos = new ArrayList<>();
        timedVideos.add(new Video(201, "Hash lesson", "", null, "missing"));
        timedVideos.add(new Video(202, "A different lesson", "", "", "timed", captions));
        timedVideos.add(new Video(203, "Untimed lesson", "", "hashing explained", "untimed"));
        SearchEngine timedEngine = new SearchEngine(timedVideos);
        WatchHistory timedHistory = new WatchHistory(2);
        for (boolean transcriptMode : new boolean[]{false, true}) {
            ArrayList<SearchResult> matches = timedEngine.searchIndexed("hash", transcriptMode);
            same(matches, timedEngine.searchBaseline("hash", transcriptMode));
            check(matches.size() == (transcriptMode ? 3 : 1), "Mode controls transcript matches");
            check(matches.get(0).getVideo().getId() == 201 && matches.get(0).getScore() == 3,
                    "Missing transcript still allows title matches");
            check(new AlgorithmComparison(timedEngine, "hash", "Annie", timedHistory, false, 10,
                    transcriptMode).identical, "Comparison uses same mode");
        }
        check(timedVideos.get(1).matchingCaptions("hash").size() == 2
                && timedVideos.get(1).matchingCaptions("hash").get(0).startSeconds == 18,
                "All timed prefix matches in time order");
        check(timedEngine.searchIndexed("hash", true).get(1).getScore() == 1,
                "Multiple caption hits score once per query term");
        check(videos.get(7).matchingCaptions("hash").size() >= 2, "Sample timed captions");
        System.out.println("Timed captions, missing transcripts, both modes, and comparison checks passed.");
        ArrayList<Video> realVideos = RealVideos.load(java.nio.file.Paths.get("catalogs", "real-videos.json"));
        check(realVideos.size() >= 900 && realVideos.size() <= 1000, "Expanded complete real records");
        java.util.HashSet<String> sourceIds = new java.util.HashSet<>();
        int captionCount = 0;
        for (Video video : realVideos) {
            check(sourceIds.add(video.getSourceVideoId()), "Unique source videos");
            captionCount += video.getCaptions().size();
        }
        for (int i = 0; i < 5; i++) check(realVideos.get(i).getId() == 1001 + i, "Original local IDs stable");
        System.out.println("Real catalog: " + realVideos.size() + " unique videos; " + captionCount + " captions.");
        SearchEngine realEngine = new SearchEngine(realVideos);
        WatchHistory demoHistory = new WatchHistory(2);
        System.out.printf(java.util.Locale.ROOT, "Expanded index build: %.3f ms; distinct words: %d%n",
                realEngine.getIndexBuildNanos() / 1_000_000.0, realEngine.getIndexedWordCount());
        for (String query : new String[]{"recipe", "travel", "history"}) {
            AlgorithmComparison run = new AlgorithmComparison(realEngine, query, "Annie", demoHistory, false, 10, true);
            check(run.identical && run.indexed.size() == 10, "Ten equivalent relevant results for " + query);
            for (SearchResult result : run.indexed) {
                check(Tokenizer.hasMatch(Tokenizer.tokenize(result.getVideo().getTitle()), query),
                        "Demo top ten are direct title-topic matches: " + query);
            }
            System.out.printf(java.util.Locale.ROOT,
                    "Reusable engine K=10 check [%s]: %d matching candidates, %d returned; full scan %.3f ms, indexed %.3f ms (not the uncapped UI).%n",
                    query, run.indexedCandidates, run.indexed.size(), run.baselineNanos / 1_000_000.0, run.indexedNanos / 1_000_000.0);
            check(new AlgorithmComparison(realEngine, query, "Annie", demoHistory, false, 10, false).identical,
                    "Expanded title-only agreement");
        }
        check(realEngine.homeRecommendations("Annie", demoHistory).explore, "Empty history explores");
        Video recipe = realEngine.recommendIndexed("recipe", "Annie", demoHistory, false, 10).get(0).getVideo();
        realEngine.markWatched("Annie", recipe.getId(), demoHistory);
        SearchEngine.HomeFeed home = realEngine.homeRecommendations("Annie", demoHistory);
        check(!home.explore && !home.cards.isEmpty() && home.cards.size() <= 5, "Related Home suggestions");
        System.out.println("Home demo watched: " + recipe.getTitle());
        java.util.HashSet<String> homeGroups = new java.util.HashSet<>();
        for (SearchEngine.HomeCard card : home.cards) {
            check(!demoHistory.isRecentlyWatched("Annie", card.video.getContentGroupId()), "Home excludes watched groups");
            check(homeGroups.add(card.video.getContentGroupId()), "Home excludes reposts");
            check(card.reason.equals("Because you watched " + recipe.getTitle()), "Honest seed reason");
            System.out.println("  Home: " + card.video.getTitle());
        }
        check(demoHistory.getEntryCount("Annie") == 1, "Home is read-only");
        check(realEngine.homeRecommendations("Mel", demoHistory).explore, "Home profiles independent");
        demoHistory.clearUser("Annie");
        check(realEngine.homeRecommendations("Annie", demoHistory).explore, "Clear restores Explore");
        WatchHistory sampleHomeHistory = new WatchHistory(2);
        for (SearchEngine.HomeCard card : new SearchEngine(videos).homeRecommendations("Annie", sampleHomeHistory).cards) {
            check(card.video.getId() != 2, "Explore applies known repost filtering");
        }
        Video sewing = realVideos.get(1);
        check(sewing.getSourceVideoId().equals("NGs3NPr3xG4"), "Preserved source ID");
        for (boolean mode : new boolean[]{false,true}) {
            ArrayList<SearchResult> naturalResults=realEngine.searchIndexed("how to bake a cake",mode);
            same(realEngine.searchBaseline("how to bake a cake",mode),naturalResults);
            check(!naturalResults.isEmpty(), "Real cake results remain");
            boolean cakeFound=false;
            for (SearchResult result:naturalResults) {
                Video video=result.getVideo();
                HashSet<String> words=Tokenizer.tokenize(video.getTitle());
                if(mode) words.addAll(Tokenizer.tokenize(video.getSearchableTranscript()));
                check(Tokenizer.hasMatch(words,"bake") || Tokenizer.hasMatch(words,"cake"), "No how-only candidates");
                cakeFound |= Tokenizer.hasMatch(words,"cake");
            }
            check(cakeFound,"Cake matches found");
            System.out.println("Natural query [how to bake a cake], transcript="+mode+": "+naturalResults.size()+" meaningful matches; no how-only matches.");
        }
        check(DashboardSearch.matchSource(sewing, "elastic", true).equals("Transcript"), "Real transcript-only query");
        check(DashboardSearch.matchSource(sewing, "elastic", false).equals("None"), "Absent from title");
        Video.Caption elastic = sewing.matchingCaptions("elastic").get(0);
        check(MatchText.timedUrl(sewing.getSourceUrl(), elastic.startSeconds)
                .equals("https://www.youtube.com/watch?v=NGs3NPr3xG4&t=129s"), "Real caption jump URL");
        check(elastic.startSeconds == 129.400 && elastic.endSeconds == 130.920
                && elastic.timeRange().equals("02:09.400\u201302:10.920"), "Preserved fractional caption");
        // Exercise the catalog loader with an exact, fictional caption, including punctuation and case.
        java.nio.file.Path fixture = java.nio.file.Files.createTempFile("freshfeed-caption-", ".json");
        try {
            String json = "[{\"title\":\"Workshop fixture\",\"sourceVideoId\":\"fixture\",\"captions\":["
                    + "{\"startSeconds\":12.375,\"endSeconds\":14.125,\"text\":\"Fold the Moonberry map!\"}]}]";
            java.nio.file.Files.write(fixture, json.getBytes(java.nio.charset.StandardCharsets.UTF_8));
            Video.Caption cue = RealVideos.load(fixture).get(0).matchingCaptions("moonberry").get(0);
            check(cue.text.equals("Fold the Moonberry map!") && cue.startSeconds == 12.375
                    && cue.endSeconds == 14.125, "Catalog loader preserves exact caption text and times");
        } finally {
            java.nio.file.Files.deleteIfExists(fixture);
        }
        for (boolean mode : new boolean[]{false, true}) {
            same(realEngine.searchBaseline("elastic", mode), realEngine.searchIndexed("elastic", mode));
            check(new AlgorithmComparison(realEngine, "elastic", "Annie", new WatchHistory(2), false, 10, mode).identical,
                    "Real catalog comparison");
        }
        WatchHistory realHistory = new WatchHistory(2);
        realEngine.markWatched("Annie", sewing.getId(), realHistory);
        check(realHistory.isRecentlyWatched("Annie", "youtube:NGs3NPr3xG4"), "Real watch group");
        check(realEngine.recommendIndexed("elastic", "Annie", realHistory, false, 10).stream()
                .noneMatch(result -> result.getVideo().getId() == sewing.getId()), "Real watched result excluded");
        System.out.println("Real-video JSON, fractional timestamps, search modes, comparison, and history checks passed.");
        resetChecks();
        System.out.println("Catalog: 40 videos, " + reposts + " reposts, transcripts " + shortest + "â€“" + longest + " words.");
        System.out.println("PASS: hashing retrieves IDs 8 and 9; ID 9 is Transcript match; both methods agree with Search and never changes history.");
        System.out.println("All catalog, recommendation, profile-reset, and persistence checks passed.");
    }

    private static void resetChecks() throws Exception {
        check(Arrays.equals(LocalStore.profiles(), new String[]{"Annie", "Mel", "Rasna"}), "Exactly the requested profiles in default order");
        Path folder = Files.createTempDirectory("freshfeed-reset-checks-");
        Path file = folder.resolve("freshfeed.properties");
        try {
            Files.write(file, ("version=1\ndark=false\nincludeWatched=true\nresultsLimit=1\nwindow=8\nusers=1\n"
                    + "user.0.name=Alice\nuser.0.entries=1\nuser.0.0.group=old\nuser.0.0.title=Old watch\n").getBytes(StandardCharsets.UTF_8));
            LocalStore store = new LocalStore(file);
            LocalStore.State state = store.load();
            check(state.dark && state.resultsLimit == 10 && !state.includeWatched
                    && state.history.getWindowSize() == 2 && state.history.getUsers().isEmpty(), "One-time reset restores all defaults");
            check(new String(Files.readAllBytes(file), StandardCharsets.UTF_8).contains("version=2"), "Reset marker persisted");
            state.dark = false; state.resultsLimit = 4; state.includeWatched = true;
            for (String profile : LocalStore.profiles()) state.history.markWatched(profile, "new-group", "New watch");
            store.save(state);
            for (int i = 0; i < 2; i++) {
                state = store.load();
                check(!state.dark && state.resultsLimit == 4 && state.includeWatched, "New preferences survive restarts");
                for (String profile : LocalStore.profiles()) check(state.history.getEntryCount(profile) == 1, "New watches survive restarts");
            }
        } finally { Files.deleteIfExists(file); Files.deleteIfExists(folder); }
    }

    private static void same(ArrayList<SearchResult> a, ArrayList<SearchResult> b) {
        check(a.size() == b.size(), "Result count differs");
        for (int i = 0; i < a.size(); i++) check(a.get(i).getVideo().getId() == b.get(i).getVideo().getId()
                && a.get(i).getScore() == b.get(i).getScore(), "Score or ordering differs at " + i);
    }
    private static void check(boolean condition, String message) {
        if (!condition) throw new IllegalStateException(message);
    }
}
