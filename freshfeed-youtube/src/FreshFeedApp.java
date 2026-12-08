import com.formdev.flatlaf.FlatLaf;
import javax.swing.*;
import javax.swing.border.EmptyBorder;
import java.awt.*;
import java.io.IOException;
import java.util.ArrayList;

/** Live YouTube shell. No bundled video catalog is loaded or displayed. */
public class FreshFeedApp {
    private final LocalStore store;
    private final YouTubePanel live = new YouTubePanel();
    private final LiveComparisonPanel comparison = new LiveComparisonPanel();
    private final PicksPanel picks = new PicksPanel(new YouTubeClient(), this::markLiveWatched, this::save);
    private final LocalStore.State preferences;
    private final JFrame frame = new JFrame("FreshFeed YouTube");
    private final JComboBox<String> user = new JComboBox<>(LocalStore.profiles());
    private final JComboBox<String> theme = new JComboBox<>(new String[]{"Light", "Dark"});
    private final CardLayout pages = new CardLayout();
    private final JPanel content = new JPanel(pages);
    private final ButtonGroup navigationGroup = new ButtonGroup();
    private final JPanel navigation = new JPanel(new FlowLayout(FlowLayout.LEFT, 5, 0));
    private final DefaultListModel<String> historyModel = new DefaultListModel<>();
    private final JList<String> recent = new JList<>(historyModel);
    private final JLabel historyHeading = new JLabel();
    private final JButton clear = button("Clear history");

    public static void main(String[] args) {
        try {
            LocalStore store = new LocalStore(OnlineStorage.file());
            LocalStore.State state = store.load();
            SwingUtilities.invokeLater(() -> {
                AppTheme.install(state.dark);
                new FreshFeedApp(store, state).open();
            });
        } catch (IOException exception) {
            SwingUtilities.invokeLater(() -> JOptionPane.showMessageDialog(null,
                    exception.getMessage(), "Could not load saved settings", JOptionPane.ERROR_MESSAGE));
        }
    }
    private FreshFeedApp(LocalStore store, LocalStore.State preferences) {
        this.store = store; this.preferences = preferences;
        theme.setSelectedItem(preferences.dark ? "Dark" : "Light");
    }
    private static JButton button(String text) {
        JButton button = new JButton(text);
        button.setMargin(new Insets(9, 14, 9, 14));
        return button;
    }

    private static JPanel panel(int padding) {
        JPanel panel = new JPanel(new BorderLayout(12, 12));
        panel.setBorder(new EmptyBorder(padding, padding, padding, padding));
        return panel;
    }

    private void open() {
        frame.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        JPanel root = new JPanel(new BorderLayout()); root.add(header(), BorderLayout.NORTH);
        content.add(homePage(), "Home");
        content.add(live, "Search YouTube");
        live.setWatchAction(this::markLiveWatched);
        content.add(historyPage(), "Watch history");
        content.add(new BrowsePanel(text -> { openPage("Search YouTube"); live.searchQuery(text); }), "Browse by topic");

        live.setComparison(comparison);
        live.setHideWatchedAction(hide -> { preferences.hideLiveWatched = hide; save(); refresh(); });
        root.add(content); frame.setContentPane(root);
        user.addActionListener(e -> refresh());
        theme.addActionListener(e -> switchTheme());
        clear.addActionListener(e -> { preferences.history.clearUser(currentUser()); preferences.liveHistory.clear(currentUser()); save(); refresh(); });
        frame.setMinimumSize(new Dimension(1000, 620));
        frame.setSize(1180, 720); frame.setLocationRelativeTo(null);
        refresh(); frame.setVisible(true);
    }
    private JPanel header() {
        JPanel bar = panel(14);
        JButton brand = new JButton("FreshFeed") {
            protected void paintComponent(Graphics graphics) {
                // Paint as plain text, independent of button hover/press/focus states.
                Graphics2D textGraphics = (Graphics2D) graphics.create();
                textGraphics.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING,
                        RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
                textGraphics.setFont(getFont());
                textGraphics.setColor(UIManager.getColor("Label.foreground"));
                FontMetrics metrics = textGraphics.getFontMetrics();
                Insets padding = getInsets();
                int baseline = (getHeight() - metrics.getHeight()) / 2 + metrics.getAscent();
                textGraphics.drawString(getText(), padding.left, baseline);
                textGraphics.dispose();
            }
        };
        brand.setOpaque(false);
        brand.setContentAreaFilled(false);
        brand.setBorderPainted(false);
        brand.setBorder(new EmptyBorder(3, 4, 3, 4));
        brand.setMargin(new Insets(0, 0, 0, 0));
        brand.setFocusPainted(false);
        brand.setRolloverEnabled(false);
        brand.setDisplayedMnemonicIndex(-1);
        brand.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        brand.setToolTipText("Home");
        brand.addActionListener(e -> openPage("Home"));
        brand.setFont(new Font("SansSerif", Font.BOLD, 23));
        bar.add(brand, BorderLayout.WEST);
        navigation.setVisible(true);
        for (String name : new String[]{"Search YouTube", "Watch history"}) {
            JToggleButton tab = new JToggleButton(name.equals("Watch history") ? "Watch History" : name.equals("Search YouTube") ? "Search" : name);
            tab.setFont(new Font("SansSerif", Font.PLAIN, 13));
            tab.setMargin(new Insets(9, 8, 9, 8));
            navigationGroup.add(tab); navigation.add(tab);
            tab.setActionCommand(name);
            tab.addActionListener(e -> {
                openPage(name);
            });
        }
        bar.add(navigation);
        JPanel account = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        user.getAccessibleContext().setAccessibleName("Active user");
        user.setToolTipText("Active user: watch histories are independent");
        theme.setToolTipText("Theme — saved on this computer");
        theme.getAccessibleContext().setAccessibleName("Theme: Light or Dark");
        theme.setRenderer(new DefaultListCellRenderer() {
            public Component getListCellRendererComponent(JList<?> list, Object value, int index,
                    boolean selected, boolean focused) {
                JLabel label = (JLabel) super.getListCellRendererComponent(list, value, index, selected, focused);
                label.setIcon(new ThemeIcon("Dark".equals(value)));
                label.setIconTextGap(7);
                return label;
            }
        });
        account.add(user); account.add(theme);
        JButton settings = button("Settings"); settings.addActionListener(e -> settings()); account.add(settings);
        bar.add(account, BorderLayout.EAST);
        return bar;
    }

    private void openPage(String name) {
        pages.show(content, name); navigation.setVisible(true);
        java.util.Enumeration<AbstractButton> tabs = navigationGroup.getElements();
        while (tabs.hasMoreElements()) {
            AbstractButton tab = tabs.nextElement(); tab.setSelected(name.equals(tab.getActionCommand()));
        }
    }
    private JPanel homePage() {
        JPanel page = panel(32);
        JPanel left = new JPanel(new BorderLayout(8, 12));
        JLabel browseTitle = new JLabel("Browse by topic"); browseTitle.setFont(browseTitle.getFont().deriveFont(Font.BOLD, 23f));
        left.add(browseTitle, BorderLayout.NORTH);
        JButton browse = button("Explore topics"); browse.addActionListener(e -> openPage("Browse by topic"));
        JPanel browseAction = new JPanel(new GridBagLayout()); browseAction.add(browse); left.add(browseAction);
        JPanel columns = new JPanel(new GridLayout(1, 2, 24, 0)); columns.add(left);
        columns.add(picks);
        page.add(columns); return page;
    }
    private JPanel historyPage() {
        JPanel page = panel(24);
        JPanel heading = new JPanel(new BorderLayout());
        historyHeading.setFont(new Font("SansSerif", Font.BOLD, 23));
        heading.add(historyHeading); heading.add(clear, BorderLayout.EAST); page.add(heading, BorderLayout.NORTH);
        recent.setFixedCellHeight(90);
        recent.setCellRenderer((list, value, index, selected, focused) -> {
            JLabel label = new JLabel(value);
            label.setOpaque(true); label.setBorder(new EmptyBorder(14, 18, 14, 18));
            label.setBackground(selected ? list.getSelectionBackground() : AppTheme.surface());
            label.setForeground(selected ? list.getSelectionForeground() : AppTheme.foreground());
            return label;
        });
        page.add(new JScrollPane(recent));
        JLabel note = new JLabel("Oldest first. Saved on this computer and available after restarting FreshFeed.");
        note.setToolTipText(store.getFile().toString()); page.add(note, BorderLayout.SOUTH);
        return page;
    }

    private void markLiveWatched(YouTubeClient.Item item) {
        preferences.liveHistory.mark(currentUser(), new LiveWatchHistory.Entry(item.id, item.title, item.channel, System.currentTimeMillis()));
        boolean saved = save(); refresh();
        if (saved) JOptionPane.showMessageDialog(frame, "Marked as watched for " + currentUser() + ".");
    }
    private String currentUser() { return (String) user.getSelectedItem(); }
    private void refresh() {
        picks.setProfile(currentUser(), preferences.liveHistory.entries(currentUser()), preferences.dismissed(currentUser()));
        historyHeading.setText(currentUser() + "'s watch history"); historyModel.clear();
        ArrayList<String> titles = preferences.history.getTitles(currentUser());
        for (int i = 0; i < titles.size(); i++) historyModel.addElement(String.format("%02d   %s", i + 1, titles.get(i)));
        java.time.format.DateTimeFormatter format = java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss z").withZone(java.time.ZoneId.systemDefault());
        for (LiveWatchHistory.Entry entry : preferences.liveHistory.entries(currentUser())) {
            historyModel.addElement("<html><b>" + MatchText.escape(entry.title) + "</b><br>"
                    + MatchText.escape(entry.channel) + "<br>Watched: "
                    + format.format(java.time.Instant.ofEpochMilli(entry.watchedAt)) + "</html>");
        }
        boolean empty = historyModel.isEmpty();
        if (empty) historyModel.addElement("No watched videos yet.");
        clear.setEnabled(!empty);
        String profile = currentUser();
        live.setProfileName(profile);
        live.refreshHistory(id -> preferences.liveHistory.contains(profile, id), preferences.hideLiveWatched);
    }
    private boolean save() {
        try { store.save(preferences); return true; }
        catch (IOException exception) {
            JOptionPane.showMessageDialog(frame, "Changes are in memory but could not be saved.\n"
                    + store.getFile() + "\n" + exception.getMessage(), "Local save failed", JOptionPane.ERROR_MESSAGE);
            return false;
        }
    }

    private void switchTheme() {
        boolean dark = "Dark".equals(theme.getSelectedItem());
        if (dark == preferences.dark) return;
        preferences.dark = dark; AppTheme.install(dark); FlatLaf.updateUI(); save();
    }
    /** Draw sun/moon icons so the theme menu does not depend on Windows glyph coverage. */
    private static class ThemeIcon implements Icon {
        private final boolean moon;
        ThemeIcon(boolean moon) { this.moon = moon; }
        public int getIconWidth() { return 18; }
        public int getIconHeight() { return 18; }
        public void paintIcon(Component component, Graphics graphics, int x, int y) {
            Graphics2D g = (Graphics2D) graphics.create();
            g.translate(x, y); g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.setColor(component.getForeground()); g.setStroke(new BasicStroke(1.5f));
            if (moon) {
                java.awt.geom.Area crescent = new java.awt.geom.Area(new java.awt.geom.Ellipse2D.Double(2, 2, 14, 14));
                crescent.subtract(new java.awt.geom.Area(new java.awt.geom.Ellipse2D.Double(7, 0, 13, 13)));
                g.fill(crescent);
            } else {
                g.drawOval(5, 5, 8, 8);
                for (int i = 0; i < 8; i++) {
                    double angle = i * Math.PI / 4;
                    g.drawLine(9 + (int) (6 * Math.cos(angle)), 9 + (int) (6 * Math.sin(angle)),
                            9 + (int) (8 * Math.cos(angle)), 9 + (int) (8 * Math.sin(angle)));
                }
            }
            g.dispose();
        }
    }

    private void settings() {
        JCheckBox hide = new JCheckBox("Hide watched videos from YouTube search results", preferences.hideLiveWatched);
        JPanel fields = new JPanel(new GridLayout(0, 1, 8, 8));
        fields.add(hide);
        fields.add(new JLabel("Uses the selected profile's FreshFeed history, not your YouTube account."));
        fields.add(new JLabel("Live watch history is kept until you clear it. Rewatching updates the watch time."));
        if (JOptionPane.showConfirmDialog(frame, fields, "Settings", JOptionPane.OK_CANCEL_OPTION,
                JOptionPane.PLAIN_MESSAGE) == JOptionPane.OK_OPTION) {
            preferences.hideLiveWatched = hide.isSelected(); save(); refresh();
        }
    }
}
