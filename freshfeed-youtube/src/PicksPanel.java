import javax.swing.*;
import javax.swing.border.EmptyBorder;
import java.awt.*;
import java.io.IOException;
import java.util.ArrayList;
import java.util.concurrent.ExecutionException;
import java.util.function.Consumer;

/** Requests happen only on Refresh. Profile/history changes invalidate in-flight work. */
public class PicksPanel extends JPanel {
    private final YouTubeClient client;
    private final Consumer<YouTubeClient.Item> mark;
    private final JButton refresh = new JButton("Refresh");
    private final JLabel status = new JLabel();
    private final JPanel cards = new JPanel();
    private ArrayList<LiveWatchHistory.Entry> history = new ArrayList<>();
    private String identity = "";
    private int generation;
    private SwingWorker<ArrayList<YouTubeClient.Item>, Void> worker;
    private final Runnable save;
    private java.util.Set<String> dismissed;
    private ArrayList<YouTubeClient.Item> loaded;
    private final JButton clear = new JButton("Clear dismissed choices");
    PicksPanel(YouTubeClient client, Consumer<YouTubeClient.Item> mark, Runnable save) {
        this.save = save;
        this.client = client; this.mark = mark;
        setLayout(new BorderLayout(8, 12)); setBorder(new EmptyBorder(12, 12, 12, 12));
        JPanel top = new JPanel(new BorderLayout(8, 8));
        JLabel title = new JLabel("FreshFeed Picks"); title.setFont(title.getFont().deriveFont(Font.BOLD, 23f));
        top.add(title); top.add(refresh, BorderLayout.EAST);
        JPanel notes = new JPanel(new GridLayout(0, 1, 0, 5));
        notes.add(new JLabel("FreshFeed recommendations, not YouTube's personal feed.")); notes.add(status);
        top.add(notes, BorderLayout.SOUTH); add(top, BorderLayout.NORTH);
        cards.setLayout(new BoxLayout(cards, BoxLayout.Y_AXIS));
        JScrollPane scroll = new JScrollPane(cards); scroll.getVerticalScrollBar().setUnitIncrement(18); add(scroll);
        clear.setEnabled(false);
        clear.addActionListener(e -> {
            dismissed.clear();
            save.run(); showLoaded();
        });
        add(clear, BorderLayout.SOUTH);
        refresh.setEnabled(false); refresh.addActionListener(e -> fetch());
    }
    public void setProfile(String profile, ArrayList<LiveWatchHistory.Entry> entries, java.util.Set<String> dismissed) {
        this.dismissed = dismissed;
        clear.setEnabled(!dismissed.isEmpty());
        StringBuilder key = new StringBuilder(profile);
        for (LiveWatchHistory.Entry entry : entries) key.append('|').append(entry.id).append(':').append(entry.watchedAt);
        if (identity.equals(key.toString())) return;
        loaded = null;
        identity = key.toString(); history = new ArrayList<>(entries); generation++;
        if (worker != null) worker.cancel(true);
        cards.removeAll(); cards.revalidate(); cards.repaint();
        boolean usable = !FreshFeedPicks.topics(history).isEmpty(); refresh.setEnabled(usable);
        status.setText(history.isEmpty() ? "Mark videos as watched to get FreshFeed Picks."
                : usable ? "Click Refresh for picks for " + profile + "."
                : "No useful title keywords yet. Mark another video as watched.");
    }
    private void fetch() {
        final ArrayList<LiveWatchHistory.Entry> snapshot = new ArrayList<>(history);
        final ArrayList<FreshFeedPicks.Topic> topics = FreshFeedPicks.topics(snapshot);
        if (topics.isEmpty()) return;
        final int request = ++generation;
        if (worker != null) worker.cancel(true);
        refresh.setEnabled(false); status.setText("Finding related videos...");
        worker = new SwingWorker<ArrayList<YouTubeClient.Item>, Void>() {
            protected ArrayList<YouTubeClient.Item> doInBackground() throws Exception {
                ArrayList<YouTubeClient.Item> candidates = new ArrayList<>();
                for (FreshFeedPicks.Topic topic : topics) {
                    if (isCancelled()) return new ArrayList<>();
                    candidates.addAll(client.search(topic.query, "").items);
                }
                return candidates;
            }
            protected void done() {
                if (isCancelled() || request != generation) return;
                refresh.setEnabled(true);
                try {
                    loaded = get(); showLoaded();
                } catch (InterruptedException exception) { Thread.currentThread().interrupt(); }
                catch (ExecutionException exception) {
                    status.setText(exception.getCause() instanceof IOException ? exception.getCause().getMessage() : "Could not load picks. Try Refresh again.");
                }
            }
        };
        worker.execute();
    }
    private void showLoaded() {
        clear.setEnabled(!dismissed.isEmpty());
        if (loaded == null) return;
        ArrayList<FreshFeedPicks.Pick> picks = FreshFeedPicks.rank(loaded, history, FreshFeedPicks.topics(history), dismissed);
        cards.removeAll();
        for (FreshFeedPicks.Pick pick : picks) cards.add(card(pick));
        status.setText(picks.isEmpty() ? "No eligible title matches in these results."
                : picks.size() + " picks based on your recent watch titles.");
        cards.revalidate(); cards.repaint();
    }

    private JPanel card(FreshFeedPicks.Pick pick) {
        JPanel card = new JPanel(new BorderLayout(8, 8)); card.setBorder(new EmptyBorder(12, 8, 12, 8));
        JTextArea text = new JTextArea(pick.video.title + "\n" + pick.video.channel + "\n" + pick.reason);
        text.setEditable(false); text.setLineWrap(true); text.setWrapStyleWord(true); text.setOpaque(false);
        text.setRows(5); card.add(text);
        JPanel actions = new JPanel(new FlowLayout(FlowLayout.LEFT));
        JButton open = new JButton("Open on YouTube"), watched = new JButton("Mark as watched");
        open.addActionListener(e -> {
            try { Desktop.getDesktop().browse(java.net.URI.create(pick.video.url())); }
            catch (Exception exception) { JOptionPane.showMessageDialog(this, "Open in your browser: " + pick.video.url()); }
        });
        watched.addActionListener(e -> mark.accept(pick.video));
        JButton dismiss = new JButton("Not interested");
        dismiss.addActionListener(e -> {
            dismissed.add(pick.video.id);
            save.run(); showLoaded();
        });
        actions.add(open); actions.add(watched); actions.add(dismiss); card.add(actions, BorderLayout.SOUTH);
        card.setMaximumSize(new Dimension(Integer.MAX_VALUE, 220)); return card;
    }
}
