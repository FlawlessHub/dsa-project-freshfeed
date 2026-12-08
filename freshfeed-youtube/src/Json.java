import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.Map;

/** Small JSON reader for objects, arrays, strings, and numeric caption times. */
public class Json {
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
        if (source.startsWith("true", position)) { position += 4; return Boolean.TRUE; }
        if (source.startsWith("false", position)) { position += 5; return Boolean.FALSE; }
        if (source.startsWith("null", position)) { position += 4; return null; }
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
