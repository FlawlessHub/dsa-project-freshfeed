import java.util.ArrayList;

/** A single illustrative measurement, not a statistically controlled benchmark. */
public class AlgorithmComparison {
    public final ArrayList<SearchResult> baseline;
    public final ArrayList<SearchResult> indexed;
    public final long baselineNanos;
    public final long indexedNanos;
    public final boolean identical;
    public final int recordsChecked, indexedCandidates, indexedWords;

    public AlgorithmComparison(SearchEngine engine, String query, String user,
            WatchHistory historySnapshot, boolean showWatched, int k) {
        this(engine, query, user, historySnapshot, showWatched, k, true);
    }

    public AlgorithmComparison(SearchEngine engine, String query, String user,
            WatchHistory historySnapshot, boolean showWatched, int k, boolean includeTranscript){
        this(engine, query, user, historySnapshot, showWatched, k, includeTranscript, CategoryResults.ALL);
    }

    public AlgorithmComparison(SearchEngine engine, String query, String user,
            WatchHistory historySnapshot, boolean showWatched, int k, boolean includeTranscript, String category){
        long start = System.nanoTime();
        baseline = select(engine.recommendBaseline(query, user, historySnapshot, showWatched, k, includeTranscript), category);
        baselineNanos = System.nanoTime() - start;
        start = System.nanoTime();
        SearchEngine.Recommendation run = engine.inspectIndexed(query, user, historySnapshot, showWatched, k, includeTranscript);
        indexed = select(run.results, category);
        indexedNanos = System.nanoTime() - start;
        recordsChecked = engine.getCatalogSize(); // scoreBaseline visits every record.
        indexedCandidates = run.matching;
        indexedWords = engine.getIndexedWordCount();
        boolean equal = baseline.size() == indexed.size();
        for (int i = 0; equal && i < baseline.size(); i++) {
            equal = baseline.get(i).getVideo().getId() == indexed.get(i).getVideo().getId()
                    && baseline.get(i).getScore() == indexed.get(i).getScore();
        }
        identical = equal;
    }

    private static ArrayList<SearchResult> select(ArrayList<SearchResult> ranked, String category) {
        ArrayList<SearchResult> results = new ArrayList<>();
        for (SearchResult result : ranked) if (CategoryResults.accepts(result.getVideo(), category)) results.add(result);
        return results;
    }
}
