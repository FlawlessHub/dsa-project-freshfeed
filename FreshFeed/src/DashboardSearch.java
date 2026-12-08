import java.util.ArrayList;

/** Query-specific display information, independent of Swing. */
public class DashboardSearch {
    public final ArrayList<SearchResult> results;
    public final ArrayList<SearchEngine.Repost> reposts;
    public final int matching, watched, duplicates, truncated;

    public DashboardSearch(SearchEngine engine, String query, String user,
                           WatchHistory history, boolean showWatched, int k) {
        this(engine, query, user, history, showWatched, k, true);
    }

    public DashboardSearch(SearchEngine engine, String query, String user,
                           WatchHistory history, boolean showWatched, int k, boolean includeTranscript){
        this(engine.inspectIndexed(query, user, history, showWatched, k, includeTranscript));
    }

    public DashboardSearch(SearchEngine.Recommendation run) {
        results = run.results;
        reposts = run.reposts;
        matching = run.matching;
        watched = run.watched;
        duplicates = reposts.size();
        truncated = run.truncated;
    }

    public static String matchSource(Video video, String query) {
        return matchSource(video, query, true);
    }
    public static String matchSource(Video video, String query, boolean includeTranscript) {
        boolean title = false, transcript = false;
        for (String term : Tokenizer.tokenize(query)) {
            title |= Tokenizer.hasMatch(Tokenizer.tokenize(video.getTitle()), term);
            transcript |= includeTranscript && Tokenizer.hasMatch(Tokenizer.tokenize(video.getSearchableTranscript()), term);
        }
        return title && transcript ? "Both" : title ? "Title" : transcript ? "Transcript" : "None";
    }
}
