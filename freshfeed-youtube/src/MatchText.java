import java.util.ArrayList;

/** Escapes supplied text before adding HTML. Matching stays in Tokenizer. */
public class MatchText {
    /** Preserve the source URL's other parameters and fragment while replacing all t values. */
    public static String timedUrl(String sourceUrl, double startSeconds) {
        int fragmentAt = sourceUrl.indexOf('#');
        String fragment = fragmentAt < 0 ? "" : sourceUrl.substring(fragmentAt);
        String address = fragmentAt < 0 ? sourceUrl : sourceUrl.substring(0, fragmentAt);
        int queryAt = address.indexOf('?');
        String base = queryAt < 0 ? address : address.substring(0, queryAt);
        ArrayList<String> parameters = new ArrayList<>();
        if (queryAt >= 0) {
            for (String parameter : address.substring(queryAt + 1).split("&")) {
                String key = parameter.split("=", 2)[0];
                if (!parameter.isEmpty() && !key.equals("t")) parameters.add(parameter);
            }
        }
        parameters.add("t=" + (long) Math.floor(startSeconds) + "s");
        return base + "?" + String.join("&", parameters) + fragment;
    }

    public static String sourceLink(Video video, String query, boolean includeTranscript) {
        if (video.getSourceUrl().isEmpty()) return "";
        ArrayList<Video.Caption> matches = video.matchingCaptions(query);
        if (DashboardSearch.matchSource(video, query, includeTranscript).equals("Transcript") && !matches.isEmpty()) {
            double start = matches.get(0).startSeconds;
            long seconds = (long) Math.floor(start);
            String time = String.format(java.util.Locale.ROOT, "%02d:%02d", seconds / 60, seconds % 60);
            return "<p>" + link(timedUrl(video.getSourceUrl(), start), "Watch from " + time + " on YouTube") + "</p>";
        }
        return "<p>" + link(video.getSourceUrl(), "Open source video on YouTube") + "</p>";
    }

    public static String captionLink(Video video, Video.Caption caption) {
        if (video.getSourceUrl().isEmpty()) return escape(caption.timeRange());
        return link(timedUrl(video.getSourceUrl(), caption.startSeconds), caption.timeRange());
    }

    private static String link(String url, String label) {
        return "<a href=\"" + escape(url) + "\">" + escape(label) + "</a>";
    }

    public static String escape(String text) {
        return text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
                .replace("\"", "&quot;").replace("\n", "<br>");
    }

    public static String highlight(String text, String query) {
        StringBuilder html = new StringBuilder();
        int position = 0;
        for (int[] range : Tokenizer.matchingRanges(text, query)) {
            html.append(escape(text.substring(position, range[0])));
            html.append("<span style='background-color:").append(AppTheme.highlightBackground())
                    .append(";color:").append(AppTheme.highlightForeground()).append("'><b>")
                    .append(escape(text.substring(range[0], range[1]))).append("</b></span>");
            position = range[1];
        }
        return html.append(escape(text.substring(position))).toString();
    }

    public static String excerpt(String text, String query) {
        if (text.length() <= 120) { return text; }
        ArrayList<int[]> matches = Tokenizer.matchingRanges(text, query);
        int hit = matches.isEmpty() ? 0 : matches.get(0)[0];
        int start = Math.max(0, hit - 35);
        // Move outwards to whole-word boundaries so snippets do not invent partial matches.
        while (start > 0 && Character.isLetterOrDigit(text.codePointAt(start))) { start--; }
        int end = Math.min(text.length(), start + 120);
        if (!matches.isEmpty()) { end = Math.max(end, matches.get(0)[1]); }
        while (end < text.length() && Character.isLetterOrDigit(text.codePointAt(end))) { end++; }
        return (start > 0 ? "... " : "") + text.substring(start, end).trim()
                + (end < text.length() ? " ..." : "");
    }
}
