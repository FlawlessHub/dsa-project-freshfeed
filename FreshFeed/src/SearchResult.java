public class SearchResult {
    private final Video video;
    private final int score;
    private final int matchedTerms;

    public SearchResult(Video video, int score) {
        this(video, score, 0);
    }

    public SearchResult(Video video, int score, int matchedTerms) {
        this.matchedTerms = matchedTerms;
        this.video = video;
        this.score = score;
    }

    public int getMatchedTerms() { return matchedTerms; }
    public Video getVideo() { return video; }
    public int getScore() { return score; }
}
