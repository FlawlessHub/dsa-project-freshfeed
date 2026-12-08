import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.Map;

/** Loads the small, attributed JSON demo catalog without external dependencies. */
public class RealVideos {
    public static ArrayList<Video> load(Path file) throws IOException {
        try {
            Object parsed = new Json(new String(Files.readAllBytes(file), StandardCharsets.UTF_8)).read();
            ArrayList<Video> videos = new ArrayList<>();
            for (Object entry : (ArrayList<?>) parsed) {
                Map<?, ?> row = (Map<?, ?>) entry;
                String sourceId = (String) row.get("sourceVideoId");
                ArrayList<Video.Caption> captions = new ArrayList<>();
                for (Object value : (ArrayList<?>) row.get("captions")) {
                    Map<?, ?> caption = (Map<?, ?>) value;
                    captions.add(new Video.Caption(((Number) caption.get("startSeconds")).doubleValue(),
                            ((Number) caption.get("endSeconds")).doubleValue(), (String) caption.get("text")));
                }
                int id = row.containsKey("id") ? ((Number) row.get("id")).intValue() : 1001 + videos.size();
                // A shared group is accepted only when explicitly annotated in the catalog.
                String group = row.containsKey("contentGroupId") ? (String) row.get("contentGroupId") : "youtube:" + sourceId;
                ArrayList<String> categories = new ArrayList<>();
                if (row.containsKey("categories")) {
                    for (Object category : (ArrayList<?>) row.get("categories")) categories.add((String) category);
                }
                videos.add(new Video(id, (String) row.get("title"),
                        "Source: " + row.get("sourceUrl") + "\nDataset: " + row.get("dataset"),
                        "", group, captions, sourceId, (String) row.get("sourceUrl"), categories));
            }
            return videos;
        } catch (RuntimeException exception) {
            throw new IOException("Invalid real-video catalog: " + file, exception);
        }
    }

    /** Small JSON reader for objects, arrays, strings, and numeric caption times. */
    private static class Json {
        private final String source;
        private int position;
        Json(String source) { this.source = source; }
        Object read() {
            Object result = value();
            space();
            if (position != source.length()) throw new IllegalArgumentException("Trailing JSON data");
            return result;
        }
        private void space() {
            while (position < source.length() && Character.isWhitespace(source.charAt(position))) position++;
        }
        private boolean take(char expected) {
            space();
            if (position < source.length() && source.charAt(position) == expected) { position++; return true; }
            return false;
        }
        private void require(char expected) {
            if (!take(expected)) throw new IllegalArgumentException("Expected " + expected + " at " + position);
        }
        private Object value() {
            space();
            if (source.charAt(position) == '"') return string();
            if (take('[')) {
                ArrayList<Object> values = new ArrayList<>();
                if (take(']')) return values;
                do { values.add(value()); } while (take(','));
                require(']'); return values;
            }
            if (take('{')) {
                Map<String, Object> values = new LinkedHashMap<>();
                if (take('}')) return values;
                do { String key = string(); require(':'); values.put(key, value()); } while (take(','));
                require('}'); return values;
            }
            int start = position;
            while (position < source.length() && "-+0123456789.eE".indexOf(source.charAt(position)) >= 0) position++;
            return Double.valueOf(source.substring(start, position));
        }
        private String string() {
            require('"');
            StringBuilder result = new StringBuilder();
            while (position < source.length()) {
                char character = source.charAt(position++);
                if (character == '"') return result.toString();
                if (character == '\\') {
                    char escaped = source.charAt(position++);
                    switch (escaped) {
                        case '"': case '\\': case '/': result.append(escaped); break;
                        case 'n': result.append('\n'); break;
                        case 'r': result.append('\r'); break;
                        case 't': result.append('\t'); break;
                        case 'b': result.append('\b'); break;
                        case 'f': result.append('\f'); break;
                        case 'u':
                            result.append((char) Integer.parseInt(source.substring(position, position + 4), 16));
                            position += 4; break;
                        default: throw new IllegalArgumentException("Invalid JSON escape");
                    }
                } else {
                    if (character < 32) throw new IllegalArgumentException("Unescaped control character");
                    result.append(character);
                }
            }
            throw new IllegalArgumentException("Unterminated string");
        }
    }
}
