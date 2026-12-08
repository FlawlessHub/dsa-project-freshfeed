import javax.swing.*;
import javax.swing.border.EmptyBorder;
import javax.imageio.ImageIO;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.concurrent.CancellationException;
import java.util.concurrent.ExecutionException;

/** Separate live-search screen. Typing, opening it, and changing profiles never make requests. */
public class YouTubePanel extends JPanel {
    private final YouTubeClient client;
    private final ArrayList<YouTubeClient.Item> fetched = new ArrayList<>();
    private final JButton mark = new JButton("Mark as watched");
    private java.util.function.Predicate<String> watched = id -> false;
    private java.util.function.Consumer<YouTubeClient.Item> onWatch = item -> {};
    private boolean hideWatched;
    private final JCheckBox hideControl = new JCheckBox("Hide watched");
    private java.util.function.Consumer<Boolean> onHideWatched = hide -> {};
    private final JTabbedPane resultViews = new JTabbedPane();
    public void setHideWatchedAction(java.util.function.Consumer<Boolean> action) { onHideWatched = action; }
    private LiveComparisonPanel comparison;
    private String profile = "";
    public void setComparison(LiveComparisonPanel comparison) { this.comparison = comparison; resultViews.addTab("Algorithm comparison", comparison); }
    public void setProfileName(String profile) { this.profile = profile; }
    public void setWatchAction(java.util.function.Consumer<YouTubeClient.Item> action) { onWatch = action; }
    public void refreshHistory(java.util.function.Predicate<String> membership, boolean hide) {
        watched = membership; hideWatched = hide; hideControl.setSelected(hide); rebuildResults();
    }
    private void rebuildResults() {
        if (comparison != null) comparison.update(fetched, submitted, profile, watched, hideWatched);
        YouTubeClient.Item selected = results.getSelectedValue();
        model.clear();
        for (YouTubeClient.Item item : fetched) if (!hideWatched || !watched.test(item.id)) model.addElement(item);
        if (selected != null) results.setSelectedValue(selected, true);
        if (results.getSelectedIndex() < 0 && !model.isEmpty()) results.setSelectedIndex(0);
        showSelected();
        if (!submitted.isEmpty()) status.setText(model.size() + " results shown / " + fetched.size()
                + " fetched for \"" + submitted + "\" · " + (fetched.size() - model.size()) + " watched hidden"
                + (nextPage.isEmpty() ? " · End of results" : " · Load more available"));
    }
    private final JTextField query = new JTextField();
    private final QuerySuggestions suggestions;
    private final JButton search = new JButton("Search YouTube"), more = new JButton("Load more");
    private final JLabel status = new JLabel("Enter a query and submit to search YouTube.");
    private final DefaultListModel<YouTubeClient.Item> model = new DefaultListModel<>();
    private final JList<YouTubeClient.Item> results = new JList<YouTubeClient.Item>(model) {
        public boolean getScrollableTracksViewportWidth() { return true; }
    };
    private final JEditorPane details = new JEditorPane("text/html", "");
    private final HashMap<String, ImageIcon> thumbnails = new HashMap<>();
    private final HashSet<String> imageFinished = new HashSet<>();
    private final HashSet<String> displayedIds = new HashSet<>();
    private String submitted = "", nextPage = "";
    private int generation;
    private SwingWorker<YouTubeClient.Page, Void> worker;
    private SwingWorker<Void, Thumbnail> imageWorker;

    public YouTubePanel() { this(new YouTubeClient()); }
    YouTubePanel(YouTubeClient client) {
        this.client = client;
        suggestions = new QuerySuggestions(query, this::searchQuery);
        setLayout(new BorderLayout(12, 12)); setBorder(new EmptyBorder(20, 20, 20, 20));
        JPanel top = new JPanel(new BorderLayout(10, 10));
        query.setFont(query.getFont().deriveFont(18f)); query.setPreferredSize(new Dimension(300, 42));
        query.putClientProperty("JTextField.placeholderText", "Search YouTube (online)");
        query.getAccessibleContext().setAccessibleName("YouTube query");
        top.add(query); top.add(search, BorderLayout.EAST);
        JPanel filters = new JPanel(new FlowLayout(FlowLayout.LEFT, 10, 0)); filters.add(hideControl); filters.add(status);
        hideControl.addActionListener(e -> onHideWatched.accept(hideControl.isSelected()));
        top.add(filters, BorderLayout.SOUTH); add(top, BorderLayout.NORTH);
        results.setFixedCellHeight(110); results.setFixedCellWidth(400);
        results.setSelectionMode(ListSelectionModel.SINGLE_SELECTION); results.setCellRenderer(new Renderer());
        details.setEditable(false); details.putClientProperty(JEditorPane.HONOR_DISPLAY_PROPERTIES, Boolean.TRUE);
        details.addHyperlinkListener(event -> {
            if (event.getEventType() == javax.swing.event.HyperlinkEvent.EventType.ACTIVATED) {
                try { Desktop.getDesktop().browse(event.getURL().toURI()); }
                catch (Exception exception) { JOptionPane.showMessageDialog(this, "Open this link in your browser: " + event.getURL()); }
            }
        });
        JSplitPane split = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT, new JScrollPane(results), detailPanel());
        split.setResizeWeight(.6); split.setDividerLocation(600); resultViews.addTab("Results", split); add(resultViews);
        JPanel bottom = new JPanel(new BorderLayout(10, 0));
        
        bottom.add(more, BorderLayout.EAST); more.setVisible(false); add(bottom, BorderLayout.SOUTH);
        results.addListSelectionListener(e -> { if (!e.getValueIsAdjusting()) showSelected(); });
        search.addActionListener(e -> { suggestions.hide(); submit(false); });
        more.addActionListener(e -> submit(true));
        mark.setEnabled(false);
        mark.addActionListener(e -> {
            YouTubeClient.Item item = results.getSelectedValue();
            if (item != null) onWatch.accept(item);
        });
    }

    public void searchQuery(String text) {
        query.setText(text); suggestions.hide(); resultViews.setSelectedIndex(0); submit(false); query.requestFocusInWindow();
    }

    private JPanel detailPanel() {
        JPanel panel = new JPanel(new BorderLayout(8, 8));
        panel.add(mark, BorderLayout.NORTH); panel.add(new JScrollPane(details)); return panel;
    }

    private void submit(boolean append) {
        String text = append ? submitted : query.getText().trim();
        if (text.isEmpty()) { status.setText("Enter a YouTube search query."); return; }
        if (append && nextPage.isEmpty()) return;
        int request = ++generation;
        if (worker != null) worker.cancel(true);
        if (imageWorker != null) imageWorker.cancel(true);
        String token = append ? nextPage : "";
        if (!append) {
            submitted = text; nextPage = ""; model.clear(); fetched.clear(); displayedIds.clear();
            if (comparison != null) { comparison.reset(); comparison.update(fetched, submitted, profile, watched, hideWatched); }
            thumbnails.clear(); imageFinished.clear(); details.setText("");
        }
        more.setEnabled(false); more.setVisible(append);
        status.setText("Searching YouTube for \"" + text + "\"...");
        worker = new SwingWorker<YouTubeClient.Page, Void>() {
            protected YouTubeClient.Page doInBackground() throws Exception { return client.search(text, token); }
            protected void done() {
                if (isCancelled() || request != generation) return;
                try {
                    YouTubeClient.Page page = get();
                    for (YouTubeClient.Item item : page.items) if (displayedIds.add(item.id)) fetched.add(item);
                    // A repeated token would keep returning the same page forever.
                    nextPage = page.nextPageToken.equals(token) ? "" : page.nextPageToken;
                    more.setVisible(!nextPage.isEmpty()); more.setEnabled(!nextPage.isEmpty());
                    rebuildResults();
                    loadThumbnails(request);
                } catch (CancellationException ignored) {
                } catch (InterruptedException exception) { Thread.currentThread().interrupt();
                } catch (ExecutionException exception) {
                    Throwable cause = exception.getCause();
                    status.setText(cause instanceof IOException ? cause.getMessage() : "YouTube search failed. Try again.");
                    more.setVisible(append && !nextPage.isEmpty()); more.setEnabled(append && !nextPage.isEmpty());
                }
            }
        };
        worker.execute();
    }

    private static class Thumbnail {
        final String id; final ImageIcon image;
        Thumbnail(String id, ImageIcon image) { this.id = id; this.image = image; }
    }
    private void loadThumbnails(int request) {
        ArrayList<YouTubeClient.Item> pending = new ArrayList<>();
        for (YouTubeClient.Item item : fetched) if (!imageFinished.contains(item.id)) pending.add(item);
        imageWorker = new SwingWorker<Void, Thumbnail>() {
            protected Void doInBackground() {
                for (YouTubeClient.Item item : pending) {
                    if (isCancelled()) break;
                    ImageIcon icon = null;
                    try {
                        BufferedImage image = ImageIO.read(new ByteArrayInputStream(YouTubeClient.thumbnail(item.thumbnail)));
                        if (image != null) icon = new ImageIcon(image.getScaledInstance(120, 90, Image.SCALE_SMOOTH));
                    } catch (IOException | RuntimeException ignored) { /* A failed image does not discard the video. */ }
                    if (!isCancelled()) publish(new Thumbnail(item.id, icon));
                }
                return null;
            }
            protected void process(List<Thumbnail> images) {
                if (isCancelled() || request != generation) return;
                for (Thumbnail image : images) { imageFinished.add(image.id); if (image.image != null) thumbnails.put(image.id, image.image); }
                results.repaint();
            }
        };
        imageWorker.execute();
    }

    private void showSelected() {
        YouTubeClient.Item item = results.getSelectedValue();
        mark.setEnabled(item != null);
        details.setText(item == null ? "" : detailsHtml(item));
        details.setCaretPosition(0);
    }
    static String detailsHtml(YouTubeClient.Item item) {
        StringBuilder html = new StringBuilder("<html><body style='font-family:SansSerif;font-size:13pt;margin:14px'>");
        html.append("<h2>").append(MatchText.escape(item.title)).append("</h2><p>Channel: ")
                .append(MatchText.escape(item.channel)).append("</p><p><a href=\"").append(item.url())
                .append("\">Open video on YouTube</a></p>");
        return html.append("<p>Opening or selecting a live result does not mark it watched.</p></body></html>").toString();
    }

    private class Renderer extends JPanel implements ListCellRenderer<YouTubeClient.Item> {
        private final JLabel image = new JLabel(), text = new JLabel();
        Renderer() { setLayout(new BorderLayout(12, 0)); image.setPreferredSize(new Dimension(120, 90)); add(image, BorderLayout.WEST); add(text); }
        public Component getListCellRendererComponent(JList<? extends YouTubeClient.Item> list, YouTubeClient.Item item,
                int index, boolean selected, boolean focused) {
            setBorder(new EmptyBorder(10, 10, 10, 10));
            setBackground(selected ? list.getSelectionBackground() : list.getBackground());
            text.setForeground(selected ? list.getSelectionForeground() : list.getForeground());
            image.setForeground(text.getForeground()); image.setIcon(thumbnails.get(item.id));
            image.setText(thumbnails.containsKey(item.id) ? "" : imageFinished.contains(item.id) ? "Image unavailable" : "Loading image...");
            text.setText("<html><b>" + MatchText.escape(item.title) + "</b><br>" + MatchText.escape(item.channel) + "</html>");
            setToolTipText(item.title + " â€” " + item.channel); return this;
        }
    }
}
