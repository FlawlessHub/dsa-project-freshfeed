import java.util.ArrayList;
import java.util.HashSet;

/** Framework-free checks: failures throw even when Java assertions are disabled. */
public class SearchChecks {
    private static void check(boolean ok, String message) { if (!ok) throw new IllegalStateException(message); }
    public static void main(String[] args) {
        run(new SearchEngine(SearchFixtures.load()));
        System.out.println("All correctness checks passed.");
    }

    public static void run(SearchEngine engine) {
        check(Tokenizer.tokenize("how to bake a cake").equals(new HashSet<>(java.util.Arrays.asList("bake", "cake"))), "Natural-language stop words");
        ArrayList<Video> natural = new ArrayList<>();
        natural.add(new Video(201, "How networks work", "Routers connect computers", "n1"));
        natural.add(new Video(202, "Cake", "cake", "n2"));
        natural.add(new Video(203, "Kitchen lesson", "bake a cake", "n3"));
        natural.add(new Video(204, "Bake cake", "", "n4"));
        SearchEngine naturalEngine = new SearchEngine(natural);
        expect(naturalEngine, "how to bake a cake", new int[]{204,203,202}, new int[]{6,2,4});
        expect(naturalEngine, "how to a", new int[]{}, new int[]{});
        check(naturalEngine.searchIndexed("how to bake a cake", false).get(0).getVideo().getId()==204, "Title-only coverage preference");
        check(Tokenizer.matchingRanges("how to bake a cake", "how to bake a cake").size()==2, "Highlight meaningful terms only");
        for (boolean mode : new boolean[]{false,true}) check(new AlgorithmComparison(naturalEngine,
                "how to bake a cake", "Annie", new WatchHistory(2), false, 10, mode).identical, "Natural query comparison equality");
        // Independent expected scores catch mistakes shared by both algorithms.
        expect(engine, "cricket six", new int[]{1, 2, 4, 3, 7, 5}, new int[]{8, 8, 5, 2, 3, 1});
        expect(engine, "CRICKET, cricket SIX! six", new int[]{1, 2, 4, 3, 7, 5}, new int[]{8, 8, 5, 2, 3, 1});
        expect(engine, "six", new int[]{1, 2, 7, 3, 4}, new int[]{4, 4, 3, 1, 1});
        expect(engine, "football", new int[]{6}, new int[]{4});
        expect(engine, "cricket unknownword", new int[]{1, 2, 4, 3, 5}, new int[]{4, 4, 4, 1, 1});
        for (String query : new String[]{"", "   ", "!?", "a is are in", "sixes", "unknownword"}) {
            expect(engine, query, new int[]{}, new int[]{});
        }
        expect(engine, "crick", new int[]{1, 2, 4, 3, 5}, new int[]{4, 4, 4, 1, 1});
        ArrayList<Video> prefixVideos = new ArrayList<>();
        prefixVideos.add(new Video(101, "Hashing HashMap", "hash hashing hashmap", "p1"));
        prefixVideos.add(new Video(102, "crash rehash", "rehash crash", "p2"));
        prefixVideos.add(new Video(103, "The", "being", "p3"));
        SearchEngine prefixes = new SearchEngine(prefixVideos);
        expect(prefixes, "HASH hash", new int[]{101}, new int[]{4});
        expect(prefixes, "hash hashing", new int[]{101}, new int[]{8});
        expect(prefixes, "hashing", new int[]{101}, new int[]{4});
        expect(prefixes, "th", new int[]{}, new int[]{});
        expect(prefixes, "bei", new int[]{}, new int[]{});
        expect(prefixes, "a an the am is are was were be been being at by for from in into of on to with and or but",
                new int[]{}, new int[]{});
        if (Tokenizer.matchingRanges("hashing rehash HashMap", "hash").size() != 2
                || !Tokenizer.matchingRanges("the being", "th bei").isEmpty()) fail("prefix highlights");
        // Exercise every sample token and all token pairs, reusing the same index.
        HashSet<String> vocabulary = new HashSet<>();
        for (Video video : SearchFixtures.load()) {
            vocabulary.addAll(Tokenizer.tokenize(video.getTitle()));
            vocabulary.addAll(Tokenizer.tokenize(video.getTranscript()));
        }
        for (String first : vocabulary) {
            same(first, engine.searchBaseline(first), engine.searchIndexed(first));
            for (String second : vocabulary) {
                String query = first + " " + second;
                same(query, engine.searchBaseline(query), engine.searchIndexed(query));
            }
        }
        SearchEngine empty = new SearchEngine(new ArrayList<Video>());
        expect(empty, "cricket", new int[]{}, new int[]{});
        ArrayList<Video> duplicateIds = SearchFixtures.load();
        duplicateIds.add(duplicateIds.get(0));
        boolean rejected = false;
        try { new SearchEngine(duplicateIds); }
        catch (IllegalArgumentException exception) { rejected = true; }
        if (!rejected) { throw new IllegalStateException("Duplicate IDs were accepted"); }
    }

    private static void expect(SearchEngine engine, String query, int[] ids, int[] scores) {
        ArrayList<SearchResult> baseline = engine.searchBaseline(query);
        same(query, baseline, engine.searchIndexed(query));
        if (baseline.size() != ids.length) { fail(query); }
        for (int i = 0; i < ids.length; i++) {
            if (baseline.get(i).getVideo().getId() != ids[i]
                    || baseline.get(i).getScore() != scores[i]) { fail(query); }
        }
    }

    private static void same(String query, ArrayList<SearchResult> a, ArrayList<SearchResult> b) {
        if (a.size() != b.size()) { fail(query); }
        for (int i = 0; i < a.size(); i++) {
            if (a.get(i).getVideo().getId() != b.get(i).getVideo().getId()
                    || a.get(i).getScore() != b.get(i).getScore()) { fail(query); }
        }
    }

    private static void fail(String query) {
        throw new IllegalStateException("Unexpected scores or ordering for query: " + query);
    }
}

