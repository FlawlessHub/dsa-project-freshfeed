import java.util.ArrayDeque;
import java.util.HashMap;

/** In-memory history; LocalStore handles saving it. One W, separate entries per user. */
public class WatchHistory {
    private int windowSize;
    private final HashMap<String, UserHistory> users = new HashMap<>();

    private static class UserHistory {
        final ArrayDeque<String> entries = new ArrayDeque<>();
        final ArrayDeque<String> titles = new ArrayDeque<>();
        final HashMap<String, Integer> counts = new HashMap<>();
    }

    public WatchHistory(int windowSize) {
        resizeWindow(windowSize);
    }

    public int getWindowSize() { return windowSize; }

    public java.util.ArrayList<String> getUsers() {
        return new java.util.ArrayList<>(users.keySet());
    }

    /** An independent snapshot lets background comparisons read a stable history. */
    public WatchHistory copy() {
        WatchHistory snapshot = new WatchHistory(windowSize);
        for (String user : users.keySet()) {
            java.util.ArrayList<String> groups = getEntries(user);
            java.util.ArrayList<String> titles = getTitles(user);
            for (int i = 0; i < groups.size(); i++) {
                snapshot.markWatched(user, groups.get(i), titles.get(i));
            }
        }
        return snapshot;
    }

    /** Defensive snapshot in oldest-first order; callers cannot alter history. */
    public java.util.ArrayList<String> getEntries(String userId) {
        UserHistory history = users.get(userId);
        return history == null ? new java.util.ArrayList<String>()
                : new java.util.ArrayList<>(history.entries);
    }

    public java.util.ArrayList<String> getTitles(String userId) {
        UserHistory history = users.get(userId);
        return history == null ? new java.util.ArrayList<String>()
                : new java.util.ArrayList<>(history.titles);
    }

    public void markWatched(String userId, String contentGroupId, String title) {
        if (userId == null || contentGroupId == null || title == null) {
            throw new IllegalArgumentException("User and content group must not be null");
        }
        if (windowSize == 0) { return; }
        UserHistory history = users.get(userId);
        if (history == null) {
            history = new UserHistory();
            users.put(userId, history);
        }
        // A repeat watch is another entry, not a move or a replacement.
        history.entries.addLast(contentGroupId);
        history.titles.addLast(title);
        history.counts.put(contentGroupId, history.counts.getOrDefault(contentGroupId, 0) + 1);
        trim(history);
    }

    public boolean isRecentlyWatched(String userId, String contentGroupId) {
        UserHistory history = users.get(userId);
        return history != null && history.counts.getOrDefault(contentGroupId, 0) > 0;
    }

    public int getEntryCount(String userId) {
        UserHistory history = users.get(userId);
        return history == null ? 0 : history.entries.size();
    }

    public void clearUser(String userId) {
        users.remove(userId);
    }

    /** Shrinking expires oldest entries immediately for every user. */
    public void resizeWindow(int newWindowSize) {
        if (newWindowSize < 0) {
            throw new IllegalArgumentException("W must be nonnegative");
        }
        windowSize = newWindowSize;
        for (UserHistory history : users.values()) { trim(history); }
        // Growing does not bring back expired entries. W = 0 disables retention.
        if (windowSize == 0) { users.clear(); }
    }

    private void trim(UserHistory history) {
        while (history.entries.size() > windowSize) {
            String oldest = history.entries.removeFirst();
            history.titles.removeFirst();
            int remaining = history.counts.get(oldest) - 1;
            if (remaining == 0) { history.counts.remove(oldest); }
            else { history.counts.put(oldest, remaining); }
        }
    }
}
