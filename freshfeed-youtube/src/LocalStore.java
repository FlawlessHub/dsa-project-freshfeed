import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Properties;

/** One readable local file. Counts are rebuilt by replaying the saved queue entries. */
public class LocalStore {
    private final Path file;

    public static String[] profiles() { return new String[]{"Annie", "Mel", "Rasna"}; }

    public static class State {
        private final HashMap<String, HashSet<String>> dismissals = new HashMap<>();

        public HashSet<String> dismissed(String profile) {
            return dismissals.computeIfAbsent(profile, key -> new HashSet<>());
        }

        public boolean dark = true;
        public boolean hideLiveWatched;
        public LiveWatchHistory liveHistory = new LiveWatchHistory();
        public int resultsLimit = 10; // Legacy file field only; v2 Search/Browse always show all eligible results.
        public boolean includeWatched;
        public WatchHistory history = new WatchHistory(2);
    }

    public LocalStore(Path file) { this.file = file.toAbsolutePath(); }
    public Path getFile() { return file; }

    public State load() throws IOException {
        State state = new State();
        if (!Files.exists(file)) { return state; }
        Properties properties = new Properties();
        try (Reader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
            properties.load(reader);
        } catch (IllegalArgumentException exception) {
            throw new IOException("The local settings file is malformed: " + file, exception);
        }
        try {
            // Version 2 marks the requested one-time profile/preferences reset.
            // Once written, subsequent loads preserve all new watches and preferences.
            if ("1".equals(required(properties, "version"))) {
                save(state);
                return state;
            }
            if (!"2".equals(required(properties, "version"))) {
                throw new IllegalArgumentException("Unsupported file version");
            }
            for (String profile : profiles()) {
                String prefix = "dismissed." + profile + ".";
                if (!properties.containsKey(prefix + "count")) continue;
                int count = number(properties, prefix + "count", Integer.MAX_VALUE);
                for (int i = 0; i < count; i++) state.dismissed(profile).add(required(properties, prefix + i));
            }
            state.dark = bool(properties, "dark");
            state.includeWatched = bool(properties, "includeWatched");
            state.resultsLimit = number(properties, "resultsLimit", 1000);
            state.history = new WatchHistory(number(properties, "window", 1000));
            int userCount = number(properties, "users", 10000);
            for (int u = 0; u < userCount; u++) {
                String prefix = "user." + u + ".";
                String user = required(properties, prefix + "name");
                if (!java.util.Arrays.asList(profiles()).contains(user)) {
                    throw new IllegalArgumentException("Unknown profile: " + user);
                }
                int count = number(properties, prefix + "entries", state.history.getWindowSize());
                for (int i = 0; i < count; i++) {
                    state.history.markWatched(user, required(properties, prefix + i + ".group"),
                            required(properties, prefix + i + ".title"));
                }
            }
            state.hideLiveWatched = Boolean.parseBoolean(properties.getProperty("live.hideWatched", "false"));
            for (String profile : profiles()) {
                String prefix = "live." + profile + ".";
                if (properties.getProperty(prefix + "count") == null) continue;
                int count = number(properties, prefix + "count", Integer.MAX_VALUE);
                for (int i = 0; i < count; i++) {
                    String entry = prefix + i + ".";
                    String id = required(properties, entry + "id");
                    long time = Long.parseLong(required(properties, entry + "time"));
                    if (!id.matches("[A-Za-z0-9_-]{11}") || time < 0) throw new IllegalArgumentException("Invalid live watch entry");
                    state.liveHistory.mark(profile, new LiveWatchHistory.Entry(id,
                            required(properties, entry + "title"), required(properties, entry + "channel"), time));
                }
            }
        } catch (IllegalArgumentException exception) {
            throw new IOException("Cannot read local state at " + file + ": " + exception.getMessage(), exception);
        }
        return state;
    }

    public void save(State state) throws IOException {
        Properties properties = new Properties();
        properties.setProperty("version", "2");
        properties.setProperty("dark", String.valueOf(state.dark));
        properties.setProperty("resultsLimit", String.valueOf(state.resultsLimit));
        properties.setProperty("includeWatched", String.valueOf(state.includeWatched));
        properties.setProperty("window", String.valueOf(state.history.getWindowSize()));
        ArrayList<String> users = state.history.getUsers();
        java.util.Collections.sort(users);
        properties.setProperty("users", String.valueOf(users.size()));
        for (int u = 0; u < users.size(); u++) {
            String user = users.get(u);
            String prefix = "user." + u + ".";
            properties.setProperty(prefix + "name", user);
            ArrayList<String> groups = state.history.getEntries(user);
            ArrayList<String> titles = state.history.getTitles(user);
            properties.setProperty(prefix + "entries", String.valueOf(groups.size()));
            for (int i = 0; i < groups.size(); i++) {
                properties.setProperty(prefix + i + ".group", groups.get(i));
                properties.setProperty(prefix + i + ".title", titles.get(i));
            }
        }
        properties.setProperty("live.hideWatched", String.valueOf(state.hideLiveWatched));
        for (String profile : profiles()) {
            String prefix = "live." + profile + ".";
            ArrayList<LiveWatchHistory.Entry> entries = state.liveHistory.entries(profile);
            properties.setProperty(prefix + "count", String.valueOf(entries.size()));
            for (int i = 0; i < entries.size(); i++) {
                LiveWatchHistory.Entry entry = entries.get(i);
                String key = prefix + i + ".";
                properties.setProperty(key + "id", entry.id);
                properties.setProperty(key + "title", entry.title);
                properties.setProperty(key + "channel", entry.channel);
                properties.setProperty(key + "time", String.valueOf(entry.watchedAt));
            }
        }
        for (String profile : profiles()) {
            String prefix = "dismissed." + profile + ".";
            ArrayList<String> ids = new ArrayList<>(state.dismissed(profile));
            java.util.Collections.sort(ids);
            properties.setProperty(prefix + "count", String.valueOf(ids.size()));
            for (int i = 0; i < ids.size(); i++) properties.setProperty(prefix + i, ids.get(i));
        }
        Files.createDirectories(file.getParent());
        Path temporary = Files.createTempFile(file.getParent(), "freshfeed-", ".tmp");
        try {
            try (Writer writer = Files.newBufferedWriter(temporary, StandardCharsets.UTF_8)) {
                properties.store(writer, "FreshFeed preferences and oldest-first watch history");
            }
            try {
                Files.move(temporary, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException exception) {
                Files.move(temporary, file, StandardCopyOption.REPLACE_EXISTING);
            }
        } finally { Files.deleteIfExists(temporary); }
    }

    private static String required(Properties properties, String key) {
        String value = properties.getProperty(key);
        if (value == null) { throw new IllegalArgumentException("Missing " + key); }
        return value;
    }

    private static int number(Properties properties, String key, int maximum) {
        int value = Integer.parseInt(required(properties, key));
        if (value < 0 || value > maximum) { throw new IllegalArgumentException("Invalid " + key); }
        return value;
    }

    private static boolean bool(Properties properties, String key) {
        String value = required(properties, key);
        if (!value.equals("true") && !value.equals("false")) {
            throw new IllegalArgumentException("Invalid " + key);
        }
        return Boolean.parseBoolean(value);
    }
}
