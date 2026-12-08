public class SearchResult {
    private final Video video;
    private final int score;

    public SearchResult(Video video, int score) {
        this.video = video;
        this.score = score;
    }

    public Video getVideo() { return video; }
    public int getScore() { return score; }
}
