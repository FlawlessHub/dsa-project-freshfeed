import java.io.IOException;
import java.net.SocketTimeoutException;
import java.util.ArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import javax.swing.*;
import java.awt.*;

/** Deterministic API fixtures: no real credentials, network or saved-history writes. */
public class YouTubeChecks {
    private static String page(String id, String title, String next) {
        return "{\"nextPageToken\":\"" + next + "\",\"items\":[{\"id\":{\"videoId\":\"" + id
                + "\"},\"snippet\":{\"title\":\"" + title + "\",\"channelTitle\":\"Demo &amp; Channel\"}}],\"extra\":[true,false,null]}";
    }
    public static void main(String[] args) throws Exception {
        AtomicInteger calls = new AtomicInteger();
        YouTubeClient client = new YouTubeClient((parameters, key) -> {
            calls.incrementAndGet();
            check(!parameters.contains(key) && parameters.contains("type=video") && parameters.contains("q=cake+%26+tea"), "Encoded query; key absent from URL parameters");
            if (calls.get() == 2) check(parameters.contains("pageToken=next%2Btoken"), "Encoded page token");
            return new YouTubeClient.Response(200, page("NGs3NPr3xG4", "Cake &amp; tea", "next+token"));
        }, () -> "fixture-key-not-a-secret");
        YouTubeClient.Page first = client.search("cake & tea", "");
        check(first.items.size() == 1 && first.items.get(0).title.equals("Cake & tea")
                && first.items.get(0).channel.equals("Demo & Channel"), "API snippet parsing/HTML entity decoding");
        client.search("cake & tea", first.nextPageToken);
        check(calls.get() == 2, "One API call per requested page");
        expectError(new YouTubeClient((p,k) -> { throw new AssertionError("Missing key must not make a request"); }, () -> null), "missing");
        expectError(new YouTubeClient((p,k) -> { throw new SocketTimeoutException("fixture-secret-marker"); }, () -> "key"), "connection");
        expectError(response(403, "{\"error\":{\"errors\":[{\"reason\":\"quotaExceeded\"}],\"message\":\"fixture-secret-marker\"}}"), "quota");
        expectError(response(403, "{}"), "API key");
        expectError(response(429, "{}"), "quota");
        expectError(response(500, "{}"), "unavailable");
        expectError(response(200, "broken"), "unreadable");
        check(response(200, "{\"items\":[]}").search("cake", "").items.isEmpty(), "Empty API result");

        String html = YouTubePanel.detailsHtml(first.items.get(0));
        check(html.contains("https://www.youtube.com/watch?v=NGs3NPr3xG4"), "Regular source link retained");
        check(!html.contains("&t=") && !html.contains("Import captions"), "No catalog captions or invented timestamp");
        System.setProperty("freshfeed.dataDir", "../data");
        check(OnlineStorage.file().equals(OnlineStorage.projectRoot().resolve("data-youtube/freshfeed.properties")), "Online store ignores offline data override");
        rankingChecks();
        browseChecks();
        picksChecks();
        historyChecks();
        uiChecks();
        System.out.println("All YouTube fixture checks passed: parsing, pagination, missing key, quota/network errors, regular source links, storage isolation, submit-only requests and stale responses.");
        System.out.println("No live API request or external thumbnail download was made by these checks.");
    }
    private static void rankingChecks() {
        ArrayList<YouTubeClient.Item> items = new ArrayList<>();
        items.add(new YouTubeClient.Item("aaaaaaaaaaa", "Hash algorithms", "A", "", "hash"));
        items.add(new YouTubeClient.Item("bbbbbbbbbbb", "Hash tables Java tutorial collisions buckets", "A", "", "hash"));
        items.add(new YouTubeClient.Item("ccccccccccc", "HASH tables Java tutorial collisions buckets!", "Reupload", "", ""));
        items.add(new YouTubeClient.Item("ddddddddddd", "Hash maps explained step by step", "A", "", "hash"));
        items.add(new YouTubeClient.Item("eeeeeeeeeee", "Hash implementation examples memory speed", "A", "", "hash"));
        items.add(new YouTubeClient.Item("fffffffffff", "Hash function practical walkthrough", "B", "", "hash"));
        items.add(new YouTubeClient.Item("ggggggggggg", "Other lesson", "C", "", "hash"));
        items.add(items.get(1));
        java.util.HashSet<String> restored = new java.util.HashSet<>();
        LiveRanking rank = new LiveRanking(items, "hash hash", id -> id.equals("aaaaaaaaaaa"), true, restored);
        check(rank.repeatedIds == 1 && rank.relevance.size() == 7, "Exact IDs deduplicated");
        check(rank.relevance.get(0).score == 4 && rank.relevance.get(6).score == 1, "Title/description weighted once per distinct term");
        check(rank.reposts.size() == 1 && rank.reposts.get(0).hidden.item.id.equals("ccccccccccc")
                && rank.reposts.get(0).winner.item.id.equals("bbbbbbbbbbb"), "Possible repost keeps stronger score");
        check(rank.fresh.size() == 5 && rank.fresh.get(0).item.id.equals("bbbbbbbbbbb")
                && rank.fresh.get(1).item.id.equals("fffffffffff"), "Watched filtered and equal-score channels varied");
        check(rank.fresh.get(4).item.id.equals("ggggggggggg"), "Weak match never promoted over stronger title matches");
        check(rank.reasons.get("fffffffffff").contains("promoted") && rank.reasons.get("aaaaaaaaaaa").contains("watched"), "Promotion and filtering reasons");
        check(LiveRanking.channelsTop10(rank.fresh) == 3, "Distinct channels counted");
        restored.add("ccccccccccc");
        LiveRanking restore = new LiveRanking(items, "hash", id -> id.equals("aaaaaaaaaaa"), true, restored);
        check(restore.reposts.isEmpty() && restore.fresh.size() == 6, "Restore preserves candidate");
        LiveRanking watchedRestored = new LiveRanking(items, "hash", id -> id.equals("ccccccccccc"), true, restored);
        check(watchedRestored.reasons.get("ccccccccccc").contains("watched"), "Restore never bypasses watched preference");
        LiveRanking showWatched = new LiveRanking(items, "hash", id -> true, false, restored);
        check(showWatched.fresh.size() == 7, "Hide preference disabled");
        ArrayList<YouTubeClient.Item> numeric = new ArrayList<>();
        numeric.add(new YouTubeClient.Item("aaaaaaaaaaa", "Java hash tables complete lesson 1", "A", ""));
        numeric.add(new YouTubeClient.Item("bbbbbbbbbbb", "Java hash tables complete lesson 2", "B", ""));
        check(new LiveRanking(numeric, "hash", id -> false, false, restored).reposts.isEmpty(), "Different numbered lessons remain distinct");
        numeric.set(1, new YouTubeClient.Item("bbbbbbbbbbb", "Java hash tables complete lesson 1", "B", ""));
        check(new LiveRanking(numeric, "hash", id -> false, false, new java.util.HashSet<>()).reposts.get(0).winner.item.id.equals("aaaaaaaaaaa"), "Repost score tie uses lower ID");
        check(new LiveRanking(new ArrayList<>(), "", id -> false, true, restored).fresh.isEmpty(), "Empty loaded candidates");
        System.out.println("Live comparison fixture passed: weighted scoring, repeated IDs, watched filter, possible repost/restore, numeric guards, stable ties and soft diversity.");
    }
    private static void browseChecks() throws Exception {
        check(FreshFeedTopics.ALL.size() == 10, "Ten shared topics");
        for (FreshFeedTopics.Topic topic : FreshFeedTopics.ALL) check(topic.queries.size() >= 3 && topic.queries.size() <= 5, "Topic suggestion count");
        check(FreshFeedTopics.suggest("NET").contains("computer networks")
                && FreshFeedTopics.suggest("net").contains("network subnetting"), "Word-prefix suggestions");
        check(FreshFeedTopics.suggest("").isEmpty() && FreshFeedTopics.suggest("zzzzz").isEmpty(), "Blank and unmatched suggestions");
        AtomicInteger calls = new AtomicInteger();
        java.util.concurrent.atomic.AtomicReference<String> parameters = new java.util.concurrent.atomic.AtomicReference<>("");
        YouTubeClient client = new YouTubeClient((p,k) -> {
            calls.incrementAndGet(); parameters.set(p);
            return new YouTubeClient.Response(200, page("bbbbbbbbbbb", "Network lesson", ""));
        }, () -> "fixture-key");
        YouTubePanel[] live = new YouTubePanel[1]; BrowsePanel[] browse = new BrowsePanel[1];
        SwingUtilities.invokeAndWait(() -> {
            live[0] = new YouTubePanel(client);
            browse[0] = new BrowsePanel(live[0]::searchQuery);
            JList<?> topics = find(browse[0], JList.class);
            for (int i = 0; i < 10; i++) topics.setSelectedIndex(i);
            topics.setSelectedIndex(1);
            find(live[0], JTextField.class).setText("net");
        });
        check(calls.get() == 0, "Opening Browse, selecting topics and typing make zero API requests");
        SwingUtilities.invokeAndWait(() -> {
            JTextField field = find(live[0], JTextField.class);
            field.getActionMap().get("suggest-next").actionPerformed(new java.awt.event.ActionEvent(field, 0, ""));
            field.postActionEvent();
        });
        awaitRows(find(live[0], JList.class), 1);
        check(calls.get() == 1 && parameters.get().contains("q=computer+networks"), "Down/Enter searches selected suggestion once");
        SwingUtilities.invokeAndWait(() -> {
            check(find(live[0], JTextField.class).getText().equals("computer networks"), "Suggestion becomes editable query");
            findButton(browse[0], "DNS explained").doClick();
        });
        awaitRows(find(live[0], JList.class), 1);
        check(calls.get() == 2 && parameters.get().contains("q=DNS+explained"), "Browse button uses existing search client");
        SwingUtilities.invokeAndWait(() -> {
            JTextField field = new JTextField(); java.util.ArrayList<String> chosen = new java.util.ArrayList<>();
            QuerySuggestions dropdown = new QuerySuggestions(field, chosen::add);
            field.setText("net");
            field.getActionMap().get("suggest-previous").actionPerformed(new java.awt.event.ActionEvent(field, 0, ""));
            field.postActionEvent();
            check(chosen.get(0).equals("network subnetting"), "Up selects last suggestion");
            field.setText("net");
            field.getActionMap().get("suggest-close").actionPerformed(new java.awt.event.ActionEvent(field, 0, ""));
            field.postActionEvent(); check(chosen.get(1).equals("net"), "Escape then Enter submits typed query");
            try {
                java.lang.reflect.Field member = QuerySuggestions.class.getDeclaredField("list"); member.setAccessible(true);
                JList<?> list = (JList<?>) member.get(dropdown);
                field.setText("cake"); list.setSize(300, 30);
                java.awt.event.MouseEvent click = new java.awt.event.MouseEvent(list, java.awt.event.MouseEvent.MOUSE_CLICKED,
                        System.currentTimeMillis(), 0, 10, 10, 1, false);
                for (java.awt.event.MouseListener listener : list.getMouseListeners()) listener.mouseClicked(click);
                check(chosen.get(2).equals("cake baking"), "Mouse selects a suggestion");
            } catch (ReflectiveOperationException exception) { throw new AssertionError(exception); }
        });
        System.out.println("Browse/suggestion fixture checks passed: topics, editable queries, mouse, Down/Up/Enter/Escape and no requests while typing/browsing.");
    }
    private static void picksChecks() throws Exception {
        ArrayList<LiveWatchHistory.Entry> history = new ArrayList<>();
        history.add(new LiveWatchHistory.Entry("wwwwwwwwwww", "Easy chocolate cake tutorial", "Baker", 1000));
        ArrayList<FreshFeedPicks.Topic> topics = FreshFeedPicks.topics(history);
        check(topics.size() == 1 && topics.get(0).query.equals("chocolate cake"), "Meaningful title keywords in order");
        ArrayList<YouTubeClient.Item> candidates = new ArrayList<>();
        candidates.add(new YouTubeClient.Item("wwwwwwwwwww", "Chocolate cake", "Baker", ""));
        candidates.add(new YouTubeClient.Item("aaaaaaaaaaa", "Chocolate cake recipe", "Channel A", ""));
        candidates.add(new YouTubeClient.Item("bbbbbbbbbbb", "Chocolate cake tips", "Channel A", ""));
        candidates.add(new YouTubeClient.Item("ccccccccccc", "Chocolate cake baking", "Channel B", ""));
        candidates.add(new YouTubeClient.Item("ddddddddddd", "Car repair", "Channel C", ""));
        candidates.add(candidates.get(1));
        ArrayList<FreshFeedPicks.Pick> ranked = FreshFeedPicks.rank(candidates, history, topics, java.util.Collections.emptySet());
        check(ranked.size() == 3, "Watched IDs, duplicate IDs and unrelated titles excluded");
        check(ranked.get(0).video.id.equals("aaaaaaaaaaa") && ranked.get(1).video.id.equals("ccccccccccc"), "Deterministic ranking favors channel diversity");
        check(ranked.get(0).reason.equals("Related to Easy chocolate cake tutorial"), "Reason names actual watched title");
        check(FreshFeedPicks.topics(new ArrayList<>()).isEmpty(), "No history has no topics");
        AtomicInteger calls = new AtomicInteger();
        CountDownLatch started = new CountDownLatch(1), release = new CountDownLatch(1);
        YouTubeClient client = new YouTubeClient((parameters, key) -> {
            calls.incrementAndGet(); started.countDown();
            while (true) try { if (release.await(2, TimeUnit.SECONDS)) break; }
            catch (InterruptedException ignored) { }
            return new YouTubeClient.Response(200, page("aaaaaaaaaaa", "Chocolate cake recipe", ""));
        }, () -> "test-key");
        PicksPanel[] panel = new PicksPanel[1];
        SwingUtilities.invokeAndWait(() -> {
            panel[0] = new PicksPanel(client, item -> { throw new AssertionError("Display must not watch"); }, () -> {});
            panel[0].setProfile("Annie", history, new java.util.HashSet<>());
        });
        check(calls.get() == 0, "Picks creation and history binding make no request");
        SwingUtilities.invokeAndWait(() -> findButton(panel[0], "Refresh").doClick());
        check(started.await(3, TimeUnit.SECONDS), "Refresh triggers request");
        SwingUtilities.invokeAndWait(() -> panel[0].setProfile("Mel", new ArrayList<>(), new java.util.HashSet<>()));
        release.countDown();
        Thread.sleep(150);
        SwingUtilities.invokeAndWait(() -> {
            check(!findButton(panel[0], "Refresh").isEnabled(), "Empty profile disables Refresh");
            check(findButton(panel[0], "Open on YouTube") == null, "Old profile cannot publish late picks");
            panel[0].setProfile("Annie", history, new java.util.HashSet<>());
            findButton(panel[0], "Refresh").doClick();
        });
        boolean ready = false;
        for (int i = 0; i < 300; i++) {
            boolean[] found = new boolean[1];
            SwingUtilities.invokeAndWait(() -> found[0] = findButton(panel[0], "Open on YouTube") != null);
            if (found[0]) { ready = true; break; }
            Thread.sleep(10);
        }
        check(ready && calls.get() == 2, "Explicit refresh displays picks without automatic requests");
        SwingUtilities.invokeAndWait(() -> {
            findButton(panel[0], "Not interested").doClick();
            check(findButton(panel[0], "Open on YouTube") == null, "Dismissal exhausts cached candidates");
            findButton(panel[0], "Clear dismissed choices").doClick();
            check(findButton(panel[0], "Open on YouTube") != null, "Clear restores cached pick");
        });
        check(calls.get() == 2, "Dismiss and clear make zero extra requests");
        check(FreshFeedPicks.rank(new ArrayList<>(), history, topics, java.util.Collections.emptySet()).isEmpty(), "Empty candidates");
        ArrayList<FreshFeedPicks.Pick> after = FreshFeedPicks.rank(candidates, history, topics,
                java.util.Collections.singleton(ranked.get(0).video.id));
        check(after.size() == 2 && after.stream().noneMatch(p -> p.video.id.equals(ranked.get(0).video.id)),
                "Only dismissed ID excluded");
        System.out.println("Picks fixture: " + ranked.size() + " before, " + after.size() + " after hiding " + ranked.get(0).video.title);
        check(history.size() == 1 && history.get(0).watchedAt == 1000, "Picks leave watch history unchanged");
        System.out.println("FreshFeed Picks checks passed: topics, ranking, exclusions, diversity, reasons, explicit requests and stale-profile protection.");
    }
    private static void historyChecks() throws Exception {
        java.nio.file.Path dir = java.nio.file.Files.createTempDirectory("freshfeed-live-history-");
        java.nio.file.Path file = dir.resolve("state.properties");
        try {
            LocalStore store = new LocalStore(file);
            LocalStore.State state = new LocalStore.State();
            state.history.markWatched("Annie", "legacy", "Existing saved title");
            state.liveHistory.mark("Annie", new LiveWatchHistory.Entry("aaaaaaaaaaa", "Cake & tea", "Chef café", 1000));
            state.liveHistory.mark("Mel", new LiveWatchHistory.Entry("bbbbbbbbbbb", "Soup", "Kitchen", 2000));
            state.liveHistory.mark("Annie", new LiveWatchHistory.Entry("aaaaaaaaaaa", "Cake & tea", "Chef café", 3000));
            state.dismissed("Annie").add("ccccccccccc");
            state.hideLiveWatched = true;
            store.save(state);
            LocalStore.State loaded = store.load();
            check(loaded.dismissed("Annie").contains("ccccccccccc") && loaded.dismissed("Mel").isEmpty(), "Profile dismissal survives restart");
            loaded.dismissed("Annie").clear();
            store.save(loaded);
            check(store.load().dismissed("Annie").isEmpty(), "Cleared dismissals stay cleared");
            check(loaded.hideLiveWatched && loaded.liveHistory.entries("Annie").size() == 1, "History and hide preference survive reload; rewatch deduplicated");
            LiveWatchHistory.Entry entry = loaded.liveHistory.entries("Annie").get(0);
            check(entry.watchedAt == 3000 && entry.title.equals("Cake & tea") && entry.channel.equals("Chef café"), "Title/channel/time preserved");
            check(!loaded.liveHistory.contains("Rasna", entry.id), "Profiles independent");
            check(loaded.history.getTitles("Annie").get(0).equals("Existing saved title"), "Legacy history preserved");
            loaded.liveHistory.clear("Annie"); store.save(loaded); loaded = store.load();
            check(loaded.liveHistory.entries("Annie").isEmpty() && loaded.liveHistory.entries("Mel").size() == 1, "Clear persists for selected profile only");
        } finally { java.nio.file.Files.deleteIfExists(file); java.nio.file.Files.deleteIfExists(dir); }
    }
    private static YouTubeClient response(int status, String body) { return new YouTubeClient((p,k) -> new YouTubeClient.Response(status, body), () -> "key"); }
    private static void expectError(YouTubeClient client, String expected) throws Exception {
        try { client.search("cake", ""); throw new AssertionError("Expected error"); }
        catch (IOException error) { check(error.getMessage().contains(expected) && !error.getMessage().contains("fixture-secret-marker"), "Safe error: " + expected); }
    }
    private static void uiChecks() throws Exception {
        AtomicInteger calls = new AtomicInteger();
        CountDownLatch slowStarted = new CountDownLatch(1), releaseSlow = new CountDownLatch(1);
        YouTubeClient client = new YouTubeClient((p,k) -> {
            calls.incrementAndGet();
            if (p.contains("q=slow")) {
                slowStarted.countDown();
                // Simulate a transport that does not immediately honor cancellation.
                boolean released = false;
                while (!released) try { released = releaseSlow.await(2, TimeUnit.SECONDS); }
                catch (InterruptedException ignored) { }
                return new YouTubeClient.Response(200, page("aaaaaaaaaaa", "Old result", ""));
            }
            return new YouTubeClient.Response(200, page(p.contains("pageToken=") ? "ccccccccccc" : "bbbbbbbbbbb", "New result", p.contains("pageToken=") ? "" : "next"));
        }, () -> "key");
        YouTubePanel[] panel = new YouTubePanel[1];
        SwingUtilities.invokeAndWait(() -> { panel[0] = new YouTubePanel(client); panel[0].setComparison(new LiveComparisonPanel()); });
        JTextField field = find(panel[0], JTextField.class);
        JList<?> list = find(panel[0], JList.class);
        SwingUtilities.invokeAndWait(() -> field.setText("slow"));
        check(calls.get() == 0, "Opening panel and typing do not call API");
        SwingUtilities.invokeAndWait(field::postActionEvent);
        check(slowStarted.await(3, TimeUnit.SECONDS), "Submitted request started");
        SwingUtilities.invokeAndWait(() -> { field.setText("new"); field.postActionEvent(); });
        awaitRows(list, 1);
        releaseSlow.countDown();
        SwingUtilities.invokeAndWait(() -> check(((YouTubeClient.Item) list.getModel().getElementAt(0)).id.equals("bbbbbbbbbbb"), "Newer search owns results"));
        JButton more = findButton(panel[0], "Load more");
        SwingUtilities.invokeAndWait(more::doClick);
        awaitRows(list, 2);
        SwingUtilities.invokeAndWait(() -> check(!more.isVisible(), "Final page hides Load more"));
        check(calls.get() == 3, "No automatic page requests");
        LiveWatchHistory history = new LiveWatchHistory();
        JButton mark = findButton(panel[0], "Mark as watched");
        SwingUtilities.invokeAndWait(() -> {
            panel[0].setWatchAction(item -> {
                history.mark("Annie", new LiveWatchHistory.Entry(item.id, item.title, item.channel, 1000));
                panel[0].refreshHistory(id -> history.contains("Annie", id), true);
            });
            check(history.entries("Annie").isEmpty(), "Displaying/selecting results does not watch");
            list.setSelectedIndex(0); mark.doClick();
            check(history.entries("Annie").size() == 1 && list.getModel().getSize() == 1, "Explicit watch hides only selected ID");
            panel[0].refreshHistory(id -> history.contains("Mel", id), true);
            check(list.getModel().getSize() == 2, "Switching profile restores eligible fetched rows");
            panel[0].refreshHistory(id -> history.contains("Annie", id), false);
            check(list.getModel().getSize() == 2, "Show watched restores rows");
            panel[0].refreshHistory(id -> true, true);
            check(list.getModel().getSize() == 0 && !mark.isEnabled(), "All hidden disables marking and clears selection");
            history.clear("Annie"); panel[0].refreshHistory(id -> history.contains("Annie", id), true);
            check(list.getModel().getSize() == 2, "Clearing history restores rows");
        });
        check(calls.get() == 3, "History actions and filtering make no API requests");
        System.out.println("Live watch-history checks passed: persistence, rewatch, profiles, clear, explicit marking and cached filtering.");
    }
    private static void awaitRows(JList<?> list, int count) throws Exception {
        for (int i = 0; i < 300; i++) {
            boolean[] ready = new boolean[1];
            SwingUtilities.invokeAndWait(() -> ready[0] = list.getModel().getSize() == count);
            if (ready[0]) return;
            Thread.sleep(10);
        }
        throw new AssertionError("Background result did not arrive");
    }
    private static <T extends Component> T find(Container root, Class<T> type) {
        for (Component component : root.getComponents()) {
            if (type.isInstance(component)) return type.cast(component);
            if (component instanceof Container) { T nested = find((Container) component, type); if (nested != null) return nested; }
        }
        return null;
    }
    private static JButton findButton(Container root, String label) {
        for (Component component : root.getComponents()) {
            if (component instanceof JButton && ((JButton) component).getText().equals(label)) return (JButton) component;
            if (component instanceof Container) { JButton nested = findButton((Container) component, label); if (nested != null) return nested; }
        }
        return null;
    }
    private static void check(boolean ok, String message) { if (!ok) throw new AssertionError(message); }
}
