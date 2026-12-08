import java.util.ArrayList;

/** Immutable supplied metadata; transcripts are manually supplied. */
public class Video {
    /** Manually supplied caption timing, in seconds from the start of the video. */
    public static class Caption {
        public final double startSeconds, endSeconds;
        public final String text;
        public Caption(double startSeconds, double endSeconds, String text) {
            if (!Double.isFinite(startSeconds) || !Double.isFinite(endSeconds) || startSeconds < 0 || endSeconds <= startSeconds || text == null)
                throw new IllegalArgumentException("Invalid caption");
            this.startSeconds = startSeconds; this.endSeconds = endSeconds; this.text = text;
        }
        public String timeRange() {
            return formatTime(startSeconds) + "\u2013" + formatTime(endSeconds);
        }
        private static String formatTime(double seconds) {
            long millis = Math.round(seconds * 1000);
            return String.format(java.util.Locale.ROOT, "%02d:%02d.%03d",
                    millis / 60000, (millis / 1000) % 60, millis % 1000);
        }
    }
    private final String sourceVideoId, sourceUrl;
    public String getSourceVideoId() { return sourceVideoId; }
    public String getSourceUrl() { return sourceUrl; }
    private final ArrayList<Caption> captions;
    private final int id;
    private final String title;
    private final String description;
    private final String transcript;
    private final String contentGroupId;
    private final ArrayList<String> categories;
    public ArrayList<String> getCategories() { return new ArrayList<>(categories); }

    public Video(int id, String title, String transcript, String contentGroupId) {
        this(id, title, "", transcript, contentGroupId);
    }

    public Video(int id, String title, String description, String transcript, String contentGroupId) {
        this(id, title, description, transcript, contentGroupId, new ArrayList<Caption>());
    }

    public Video(int id, String title, String description, String transcript, String contentGroupId,
                 ArrayList<Caption> captions) {
        this(id, title, description, transcript, contentGroupId, captions, "", "");
    }

    public Video(int id, String title, String description, String transcript, String contentGroupId,
                 ArrayList<Caption> captions, String sourceVideoId, String sourceUrl) {
        this(id, title, description, transcript, contentGroupId, captions, sourceVideoId, sourceUrl,
                new ArrayList<String>());
    }

    public Video(int id, String title, String description, String transcript, String contentGroupId,
                 ArrayList<Caption> captions, String sourceVideoId, String sourceUrl, ArrayList<String> categories) {
        this.categories = new ArrayList<>(new java.util.LinkedHashSet<>(categories));
        this.sourceVideoId = sourceVideoId;
        this.sourceUrl = sourceUrl;
        this.captions = new ArrayList<>(captions);
        this.captions.sort((a, b) -> {
            int order = Double.compare(a.startSeconds, b.startSeconds);
            return order != 0 ? order : Double.compare(a.endSeconds, b.endSeconds);
        });
        this.id = id;
        this.title = title;
        this.description = description;
        this.transcript = transcript == null ? "" : transcript;
        this.contentGroupId = contentGroupId;
    }

    public String getDisplayTranscript() { return transcript.isEmpty() ? getSearchableTranscript() : transcript; }
    public ArrayList<Caption> getCaptions() { return new ArrayList<>(captions); }
    public String getSearchableTranscript() {
        StringBuilder text = new StringBuilder(transcript);
        for (Caption caption : captions) text.append(' ').append(caption.text);
        return text.toString().trim();
    }
    public ArrayList<Caption> matchingCaptions(String query) {
        ArrayList<Caption> matches = new ArrayList<>();
        for (Caption caption : captions)
            if (!Tokenizer.matchingRanges(caption.text, query).isEmpty()) matches.add(caption);
        return matches;
    }

    public int getId() { return id; }
    public String getTitle() { return title; }
    public String getDescription() { return description; }
    public String getTranscript() { return transcript; }
    public String getContentGroupId() { return contentGroupId; }
}
