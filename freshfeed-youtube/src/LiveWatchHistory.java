import java.util.ArrayList;
import java.util.HashMap;

/** One entry per YouTube ID per profile, ordered by most recent explicit watch. */
public class LiveWatchHistory {
    public static class Entry {
        public final String id, title, channel;
        public final long watchedAt;
        public Entry(String id, String title, String channel, long watchedAt) {
            this.id = id; this.title = title; this.channel = channel; this.watchedAt = watchedAt;
        }
    }
    private final HashMap<String, ArrayList<Entry>> users = new HashMap<>();
    public ArrayList<Entry> entries(String profile) {
        return new ArrayList<>(users.getOrDefault(profile, new ArrayList<Entry>()));
    }
    public boolean contains(String profile, String id) {
        ArrayList<Entry> list = users.get(profile);
        if (list == null) return false;
        for (Entry entry : list) if (entry.id.equals(id)) return true;
        return false;
    }
    public void mark(String profile, Entry entry) {
        ArrayList<Entry> list = users.computeIfAbsent(profile, key -> new ArrayList<>());
        list.removeIf(previous -> previous.id.equals(entry.id));
        list.add(entry);
    }
    public void clear(String profile) { users.remove(profile); }
}
