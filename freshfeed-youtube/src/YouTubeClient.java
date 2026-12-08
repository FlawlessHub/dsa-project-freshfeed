import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.function.Supplier;
import javax.swing.text.html.HTMLEditorKit;
import javax.swing.text.html.parser.ParserDelegator;

/** Official public search endpoint only; never fetches captions, logs keys, or writes responses. */
public class YouTubeClient {
    public static class Item {
        public final String id, title, channel, thumbnail, description;
        Item(String id, String title, String channel, String thumbnail) {
            this(id, title, channel, thumbnail, "");
        }
        Item(String id, String title, String channel, String thumbnail, String description) {
            this.description = description;
            this.id = id; this.title = title; this.channel = channel; this.thumbnail = thumbnail;
        }
        public String url() { return "https://www.youtube.com/watch?v=" + id; }
    }
    public static class Page {
        public final ArrayList<Item> items = new ArrayList<>();
        public String nextPageToken = "";
    }
    static class Response {
        final int status; final String body;
        Response(int status, String body) { this.status = status; this.body = body; }
    }
    // A narrow test seam lets checks exercise API responses without a key or network access.
    interface Transport { Response get(String queryParameters, String apiKey) throws IOException; }
    private final Transport transport;
    private final Supplier<String> keySource;
    public YouTubeClient() { this(YouTubeClient::request, () -> System.getenv("YOUTUBE_API_KEY")); }
    YouTubeClient(Transport transport, Supplier<String> keySource) { this.transport = transport; this.keySource = keySource; }

    public Page search(String query, String pageToken) throws IOException {
        if (query.trim().isEmpty()) throw new IOException("Enter a YouTube search query.");
        String key = keySource.get();
        if (key == null || key.trim().isEmpty())
            throw new IOException("YOUTUBE_API_KEY is missing. Set it in your environment, then restart IntelliJ and the app.");
        String parameters = "part=snippet&type=video&maxResults=10&q=" + encode(query.trim())
                + "&fields=" + encode("nextPageToken,items(id/videoId,snippet(title,description,channelTitle,thumbnails/default/url))");
        if (!pageToken.isEmpty()) parameters += "&pageToken=" + encode(pageToken);
        Response response;
        try { response = transport.get(parameters, key.trim()); }
        catch (IOException exception) {
            // Do not retain a transport exception: some libraries include headers/URLs in messages.
            throw new IOException("Cannot reach YouTube. Check your connection and try again.");
        }
        if (response.status != 200) throw new IOException(errorMessage(response));
        try {
            Map<?, ?> root = object(new Json(response.body).read());
            Page page = new Page(); page.nextPageToken = string(root.get("nextPageToken"));
            Object values = root.get("items");
            if (!(values instanceof ArrayList)) throw new IllegalArgumentException();
            HashSet<String> seen = new HashSet<>();
            for (Object value : (ArrayList<?>) values) {
                Map<?, ?> row = object(value), snippet = object(row.get("snippet"));
                String id = string(object(row.get("id")).get("videoId"));
                if (!id.matches("[A-Za-z0-9_-]{11}") || !seen.add(id)) continue;
                String thumbnail = string(object(object(snippet.get("thumbnails")).get("default")).get("url"));
                page.items.add(new Item(id, decode(string(snippet.get("title"))), decode(string(snippet.get("channelTitle"))), thumbnail, decode(string(snippet.get("description")))));
            }
            return page;
        } catch (RuntimeException exception) { throw new IOException("YouTube returned an unreadable response. Try again."); }
    }

    private static String errorMessage(Response response) {
        String reason = "";
        try {
            Map<?, ?> error = object(object(new Json(response.body).read()).get("error"));
            Object errors = error.get("errors");
            if (errors instanceof ArrayList && !((ArrayList<?>) errors).isEmpty())
                reason = string(object(((ArrayList<?>) errors).get(0)).get("reason"));
        } catch (RuntimeException ignored) { }
        if (response.status == 429 || reason.equals("quotaExceeded") || reason.equals("dailyLimitExceeded")
                || reason.equals("rateLimitExceeded") || reason.equals("userRateLimitExceeded"))
            return "YouTube quota or rate limit reached. Check the project's quota in Google Cloud and try later.";
        if (reason.equals("invalidPageToken")) return "This page token expired. Submit the search again.";
        if (response.status == 400 || response.status == 401 || response.status == 403)
            return "YouTube rejected the request. Check the API key, its restrictions, and that YouTube Data API v3 is enabled.";
        return "YouTube is temporarily unavailable (HTTP " + response.status + "). Try again later.";
    }
    private static Map<?, ?> object(Object value) { return value instanceof Map ? (Map<?, ?>) value : Collections.emptyMap(); }
    private static String string(Object value) { return value instanceof String ? (String) value : ""; }
    private static String encode(String value) throws UnsupportedEncodingException { return URLEncoder.encode(value, "UTF-8"); }

    private static Response request(String parameters, String key) throws IOException {
        HttpURLConnection connection = (HttpURLConnection) new URL("https://www.googleapis.com/youtube/v3/search?" + parameters).openConnection();
        connection.setConnectTimeout(6000); connection.setReadTimeout(10000);
        connection.setInstanceFollowRedirects(false);
        connection.setRequestProperty("X-Goog-Api-Key", key); // Never in URLs or logs.
        connection.setRequestProperty("Accept", "application/json");
        try {
            int status = connection.getResponseCode();
            InputStream input = status == 200 ? connection.getInputStream() : connection.getErrorStream();
            return new Response(status, input == null ? "" : new String(readLimited(input, 2_000_000), StandardCharsets.UTF_8));
        } finally { connection.disconnect(); }
    }

    static byte[] thumbnail(String url) throws IOException {
        URL source = new URL(url);
        if (!source.getProtocol().equals("https") || !source.getHost().equals("i.ytimg.com")
                || source.getUserInfo() != null || (source.getPort() != -1 && source.getPort() != 443))
            throw new IOException("Thumbnail unavailable");
        HttpURLConnection connection = (HttpURLConnection) source.openConnection();
        connection.setConnectTimeout(3000); connection.setReadTimeout(3000);
        connection.setInstanceFollowRedirects(false); // No key is ever sent to the image host.
        try {
            if (connection.getResponseCode() != 200) throw new IOException("Thumbnail unavailable");
            return readLimited(connection.getInputStream(), 1_000_000);
        } finally { connection.disconnect(); }
    }
    private static byte[] readLimited(InputStream input, int maximum) throws IOException {
        try (InputStream stream = input; ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            byte[] buffer = new byte[8192]; int count;
            while ((count = stream.read(buffer)) != -1) {
                if (Thread.currentThread().isInterrupted()) throw new InterruptedIOException();
                if (output.size() + count > maximum) throw new IOException("Response too large");
                output.write(buffer, 0, count);
            }
            return output.toByteArray();
        }
    }
    private static String decode(String value) {
        StringBuilder text = new StringBuilder();
        try {
            new ParserDelegator().parse(new StringReader(value), new HTMLEditorKit.ParserCallback() {
                public void handleText(char[] data, int position) { text.append(data); }
            }, true);
        } catch (IOException ignored) { return value; }
        return text.toString();
    }
}
