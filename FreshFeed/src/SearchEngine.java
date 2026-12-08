import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.PriorityQueue;

/** Plain Java search engine with no Swing dependency. */
public class SearchEngine {
    private final ArrayList<Video> videos;
    private final HashMap<Integer, Video> videosById = new HashMap<>();
    private final HashMap<String, ArrayList<Posting>> index = new HashMap<>();
    private final String[] sortedWords;
    private final long indexBuildNanos;

    /** One posting per word/video pair records the fields containing that word. */
    private static class Posting {
        final int videoId;
        final boolean inTitle;
        final boolean inTranscript;

        Posting(int videoId, boolean inTitle, boolean inTranscript) {
            this.videoId = videoId;
            this.inTitle = inTitle;
            this.inTranscript = inTranscript;
        }
    }

    public SearchEngine(ArrayList<Video> videos) {
        this.videos = new ArrayList<>(videos);
        for (Video video : this.videos) {
            if (videosById.put(video.getId(), video) != null) {
                throw new IllegalArgumentException("Duplicate video ID: " + video.getId());
            }
        }
        long start = System.nanoTime();
        buildIndex(); // Once after loading, never during a search.
        sortedWords = index.keySet().toArray(new String[0]);
        Arrays.sort(sortedWords);
        indexBuildNanos = System.nanoTime() - start;
    }

    public long getIndexBuildNanos() { return indexBuildNanos; }
    public int getIndexedWordCount() { return index.size(); }
    public int getCatalogSize() { return videos.size(); }

    /** Browsing has no query score; tied uploads and final results use ascending video ID. */
    public Recommendation browse(String userId, WatchHistory history, boolean showWatched) {
        HashMap<Integer, Integer> scores = new HashMap<>();
        for (Video video : videos) scores.put(video.getId(), 0);
        return recommend(scores, userId, history, showWatched, Integer.MAX_VALUE);
    }

    public ArrayList<Video> getVideos() { return new ArrayList<>(videos); }

    public static class HomeCard {
        public final Video video;
        public final String reason;
        HomeCard(Video video, String reason) { this.video = video; this.reason = reason; }
    }

    public static class HomeFeed {
        public boolean explore;
        public final ArrayList<HomeCard> cards = new ArrayList<>();
    }

    // Recommendation-only generic words; the user's normal search rules are unchanged.
    private static final HashSet<String> GENERIC_TITLE_WORDS = new HashSet<>(Arrays.asList(
            "this", "that", "these", "those", "your", "with", "what", "when", "where", "which",
            "have", "will", "they", "them", "their", "from", "about", "into", "very", "easy",
            "best", "made", "make", "making", "learn", "video", "videos", "shorts", "short",
            "part", "full", "guide", "tutorial", "today", "every", "only", "more", "most",
            "than", "ever", "need", "must", "never", "first", "brilliant", "idea", "sold",
            "everyone", "everything", "before", "after", "using", "without", "through"));

    /** Title-word suggestions use the existing index and the same watched/group/heap filter. */
    public HomeFeed homeRecommendations(String userId, WatchHistory history) {
        return homeRecommendations(userId, history, java.util.Collections.emptySet());
    }

    public HomeFeed homeRecommendations(String userId, WatchHistory history, java.util.Set<String> dismissed) {
        HashMap<Integer, Integer> scores = new HashMap<>();
        HashMap<Integer, String> reasons = new HashMap<>();
        HashMap<Integer, Integer> strongest = new HashMap<>();
        ArrayList<String> groups = history.getEntries(userId);
        ArrayList<String> watchedTitles = history.getTitles(userId);
        HashSet<String> usedGroups = new HashSet<>();
        for (int i = groups.size() - 1; i >= 0; i--) {
            String group = groups.get(i);
            if (!usedGroups.add(group)) continue;
            // History can include the other catalog. Only use groups present in this one.
            if (videos.stream().noneMatch(video -> group.equals(video.getContentGroupId()))) continue;
            String watchedTitle = watchedTitles.get(i);
            ArrayList<String> terms = new ArrayList<>();
            for (String term : Tokenizer.tokenize(watchedTitle)) {
                if (term.length() < 4 || GENERIC_TITLE_WORDS.contains(term) || !Character.isLetter(term.charAt(0))) continue;
                int titles = 0;
                if (!index.containsKey(term)) continue;
                for (Posting posting : index.get(term)) if (posting.inTitle) titles++;
                // Skip unique words and very common words: neither is a useful shared topic.
                if (titles >= 2 && titles <= Math.max(2, videos.size() / 5)) terms.add(term);
            }
            java.util.Collections.sort(terms);
            HashMap<Integer, Integer> matches = scoreIndexed(String.join(" ", terms), false);
            for (Map.Entry<Integer, Integer> match : matches.entrySet()) {
                int id = match.getKey(), score = match.getValue();
                if (dismissed.contains(videosById.get(id).getContentGroupId())) continue;
                scores.put(id, scores.getOrDefault(id, 0) + score);
                if (score > strongest.getOrDefault(id, 0)) {
                    strongest.put(id, score);
                    reasons.put(id, "Because you watched " + watchedTitle);
                }
            }
        }
        HomeFeed feed = new HomeFeed();
        ArrayList<SearchResult> related = recommend(scores, userId, history, false, 5).results;
        if (related.isEmpty()) {
            feed.explore = true;
            // A deterministic starter selection still uses watched and known-repost filtering.
            scores.clear();
            for (Video video : videos) {
                if (!dismissed.contains(video.getContentGroupId())) scores.put(video.getId(), 1);
            }
            related = recommend(scores, userId, history, false, 5).results;
        }
        for (SearchResult result : related) feed.cards.add(new HomeCard(result.getVideo(),
                feed.explore ? "Explore this video" : reasons.get(result.getVideo().getId())));
        return feed;
    }

    private void buildIndex() {
        for (Video video : videos) {
            HashSet<String> title = Tokenizer.tokenize(video.getTitle());
            HashSet<String> transcript = Tokenizer.tokenize(video.getSearchableTranscript());
            HashSet<String> words = new HashSet<>(title);
            words.addAll(transcript);
            for (String word : words) {
                ArrayList<Posting> postings = index.get(word);
                if (postings == null) {
                    postings = new ArrayList<>();
                    index.put(word, postings);
                }
                postings.add(new Posting(video.getId(), title.contains(word), transcript.contains(word)));
            }
        }
    }

    public ArrayList<SearchResult> searchBaseline(String query) {
        return searchBaseline(query, true);
    }
    public ArrayList<SearchResult> searchBaseline(String query, boolean includeTranscript) {
        return rank(scoreBaseline(query, includeTranscript), Integer.MAX_VALUE);
    }

    /** Query-only metadata travels with scores through filtering and heap ranking. */
    private static class QueryScores extends HashMap<Integer, Integer> {
        final HashMap<Integer, Integer> matchedTerms = new HashMap<>();
    }
    private static int termCount(HashMap<Integer, Integer> scores, int id) {
        return scores instanceof QueryScores ? ((QueryScores) scores).matchedTerms.getOrDefault(id, 0) : 0;
    }

    private HashMap<Integer, Integer> scoreBaseline(String query, boolean includeTranscript) {
        HashSet<String> terms = Tokenizer.tokenize(query);
        QueryScores scores = new QueryScores();
        // Scan every video's text for each search.
        for (Video video : videos) {
            HashSet<String> title = Tokenizer.tokenize(video.getTitle());
            HashSet<String> transcript = Tokenizer.tokenize(video.getSearchableTranscript());
            int score = 0, matched = 0;
            for (String term : terms) {
                boolean titleMatch = Tokenizer.hasMatch(title, term);
                boolean transcriptMatch = includeTranscript && Tokenizer.hasMatch(transcript, term);
                if (titleMatch) score += 3;
                if (transcriptMatch) score += 1;
                if (titleMatch || transcriptMatch) matched++;
            }
            if (score > 0) { scores.put(video.getId(), score); scores.matchedTerms.put(video.getId(), matched); }
        }
        return scores;
    }

    public ArrayList<SearchResult> searchIndexed(String query) {
        return searchIndexed(query, true);
    }
    public ArrayList<SearchResult> searchIndexed(String query, boolean includeTranscript) {
        return rank(scoreIndexed(query, includeTranscript), Integer.MAX_VALUE);
    }

    private HashMap<Integer, Integer> scoreIndexed(String query, boolean includeTranscript) {
        QueryScores scores = new QueryScores();
        // Matching words form a contiguous range. Combine fields before awarding points.
        for (String term : Tokenizer.tokenize(query)) {
            int first = firstWordAtOrAfter(term);
            if (first == sortedWords.length || !sortedWords[first].startsWith(term)) continue;
            HashMap<Integer, Integer> fields = new HashMap<>();
            for (int i = first; i < sortedWords.length && sortedWords[i].startsWith(term); i++) {
                for (Posting posting : index.get(sortedWords[i])) {
                    int mask = (posting.inTitle ? 1 : 0) | (includeTranscript && posting.inTranscript ? 2 : 0);
                    if (mask == 0) continue;
                    fields.put(posting.videoId, fields.getOrDefault(posting.videoId, 0) | mask);
                }
            }
            for (Map.Entry<Integer, Integer> entry : fields.entrySet()) {
                int mask = entry.getValue();
                int points = ((mask & 1) != 0 ? 3 : 0) + ((mask & 2) != 0 ? 1 : 0);
                scores.put(entry.getKey(), scores.getOrDefault(entry.getKey(), 0) + points);
                scores.matchedTerms.put(entry.getKey(), scores.matchedTerms.getOrDefault(entry.getKey(), 0) + 1);
            }
        }
        return scores;
    }

    /** Binary search for the first word greater than or equal to the query term. */
    private int firstWordAtOrAfter(String term) {
        int low = 0;
        int high = sortedWords.length;
        while (low < high) {
            int middle = low + (high - low) / 2;
            if (sortedWords[middle].compareTo(term) < 0) {
                low = middle + 1;
            } else {
                high = middle;
            }
        }
        return low;
    }

    public ArrayList<SearchResult> recommendBaseline(String query, String userId,
            WatchHistory history, boolean showWatched, int k) {
        return recommendBaseline(query, userId, history, showWatched, k, true);
    }

    public ArrayList<SearchResult> recommendBaseline(String query, String userId,
            WatchHistory history, boolean showWatched, int k, boolean includeTranscript){
        return recommend(scoreBaseline(query, includeTranscript), userId, history, showWatched, k).results;
    }

    public ArrayList<SearchResult> recommendIndexed(String query, String userId,
            WatchHistory history, boolean showWatched, int k) {
        return recommendIndexed(query, userId, history, showWatched, k, true);
    }

    public ArrayList<SearchResult> recommendIndexed(String query, String userId,
            WatchHistory history, boolean showWatched, int k, boolean includeTranscript){
        return inspectIndexed(query, userId, history, showWatched, k, includeTranscript).results;
    }

    /** The normal filter also supplies read-only facts for the hidden-reposts popup. */
    public Recommendation inspectIndexed(String query, String userId, WatchHistory history, boolean showWatched, int k) {
        return inspectIndexed(query, userId, history, showWatched, k, true);
    }

    public Recommendation inspectIndexed(String query, String userId, WatchHistory history, boolean showWatched, int k, boolean includeTranscript){
        return recommend(scoreIndexed(query, includeTranscript), userId, history, showWatched, k);
    }

    public static class Repost {
        public final SearchResult hidden, winner;
        Repost(SearchResult hidden, SearchResult winner) { this.hidden = hidden; this.winner = winner; }
        public String reason() {
            if (winner.getMatchedTerms() > hidden.getMatchedTerms()) return "Kept the upload matching more distinct query terms.";
            return winner.getScore() > hidden.getScore() ? "Kept the higher score."
                    : "Scores tied; kept the lower video ID.";
        }
    }

    public static class Recommendation {
        public ArrayList<SearchResult> results;
        public final ArrayList<Repost> reposts = new ArrayList<>();
        public int matching, watched, truncated;
    }

    /** Only an explicit watch changes history; searching never marks anything watched. */
    public void markWatched(String userId, int videoId, WatchHistory history) {
        Video video = videosById.get(videoId);
        if (video == null) { throw new IllegalArgumentException("Unknown video ID: " + videoId); }
        history.markWatched(userId, video.getContentGroupId(), video.getTitle());
    }

    private Recommendation recommend(HashMap<Integer, Integer> scores,
            String userId, WatchHistory history, boolean showWatched, int k) {
        if (k < 0) { throw new IllegalArgumentException("K must be nonnegative"); }
        Recommendation outcome = new Recommendation();
        outcome.matching = scores.size();
        ArrayList<SearchResult> eligible = new ArrayList<>();
        HashMap<String, SearchResult> bestByGroup = new HashMap<>();
        for (Map.Entry<Integer, Integer> entry : scores.entrySet()) {
            Video video = videosById.get(entry.getKey());
            String group = video.getContentGroupId();
            if (!showWatched && history.isRecentlyWatched(userId, group)) {
                outcome.watched++;
                continue;
            }
            SearchResult candidate = new SearchResult(video, entry.getValue(), termCount(scores, entry.getKey()));
            eligible.add(candidate);
            SearchResult best = bestByGroup.get(group);
            if (best == null || compareResults(candidate, best) < 0) {
                bestByGroup.put(group, candidate);
            }
        }
        QueryScores eligibleScores = new QueryScores();
        for (SearchResult best : bestByGroup.values()) {
            eligibleScores.put(best.getVideo().getId(), best.getScore());
            eligibleScores.matchedTerms.put(best.getVideo().getId(), best.getMatchedTerms());
        }
        // Pair every rejected upload with the final winner, even with three or more uploads.
        eligible.sort((a, b) -> Integer.compare(a.getVideo().getId(), b.getVideo().getId()));
        for (SearchResult candidate : eligible) {
            SearchResult winner = bestByGroup.get(candidate.getVideo().getContentGroupId());
            if (candidate != winner) outcome.reposts.add(new Repost(candidate, winner));
        }
        outcome.results = rank(eligibleScores, k);
        outcome.truncated = eligibleScores.size() - outcome.results.size();
        return outcome;
    }

    // Shared ordering for both group selection and heap ranking.
    private static int compareResults(SearchResult a, SearchResult b) {
        int byCoverage = Integer.compare(b.getMatchedTerms(), a.getMatchedTerms());
        if (byCoverage != 0) return byCoverage;
        int byScore = Integer.compare(b.getScore(), a.getScore());
        if (byScore != 0) { return byScore; }
        return Integer.compare(a.getVideo().getId(), b.getVideo().getId());
    }

    private ArrayList<SearchResult> rank(HashMap<Integer, Integer> scores, int k) {
        // Reversing score comparison gives max-heap behavior; lower ID wins ties.
        PriorityQueue<SearchResult> heap = new PriorityQueue<>(SearchEngine::compareResults);
        for (Map.Entry<Integer, Integer> entry : scores.entrySet()) {
            heap.add(new SearchResult(videosById.get(entry.getKey()), entry.getValue(), termCount(scores, entry.getKey())));
        }
        ArrayList<SearchResult> results = new ArrayList<>();
        while (!heap.isEmpty() && results.size() < k) { results.add(heap.poll()); }
        return results;
    }
}
