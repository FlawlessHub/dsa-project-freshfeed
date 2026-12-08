import com.formdev.flatlaf.FlatLaf;
import javax.swing.*;
import javax.swing.border.EmptyBorder;
import javax.swing.table.DefaultTableModel;
import java.awt.*;
import java.io.IOException;
import java.nio.file.Paths;
import java.text.ParseException;
import java.util.ArrayList;
import java.util.concurrent.CancellationException;
import java.util.concurrent.ExecutionException;

/** Swing presentation; scoring, filtering, storage, and measurements live outside this class. */
public class FreshFeedApp {
    private final SearchEngine engine;
    private final LocalStore store;
    private final LocalStore.State preferences;
    private final JFrame frame = new JFrame("FreshFeed");
    private final JTextField query = new JTextField();
    private final SuggestionIndex suggestions;
    private final JPopupMenu suggestionPopup = new JPopupMenu();
    private final DefaultListModel<String> suggestionModel = new DefaultListModel<>();
    private final JList<String> suggestionList = new JList<>(suggestionModel);
    private final JComboBox<String> category = new JComboBox<>();
    private CategoryResults categoryResults;
    private boolean updatingCategories, suppressSuggestions, browsing;
    private String selectedCategory = CategoryResults.ALL;
    private String comparisonCategory = CategoryResults.ALL;
    private final ArrayList<SearchEngine.Repost> visibleReposts = new ArrayList<>();
    private final JCheckBox includeWatchedControl = new JCheckBox("Show watched");
    private final JComboBox<String> user = new JComboBox<>(LocalStore.profiles());
    private final JComboBox<String> theme = new JComboBox<>(new String[]{"Light", "Dark"});
    private final CardLayout pages = new CardLayout();
    private final JPanel content = new JPanel(pages);
    private final JPanel homeCards = new JPanel();
    private final JScrollPane homeScroll = new JScrollPane(homeCards);
    private final JLabel homeHeading = new JLabel();
    private final DefaultListModel<SearchResult> resultModel = new DefaultListModel<>();
    private final JList<SearchResult> results = new JList<SearchResult>(resultModel) {
        public boolean getScrollableTracksViewportWidth() { return true; }
    };
    private final JTextArea title = textArea(20);
    private final JEditorPane transcript = new JEditorPane("text/html", "");
    private final JButton watch = button("Mark as watched");
    private final JButton hiddenReposts = new JButton();
    private final JComboBox<String> searchMode = new JComboBox<>(new String[]{"Title only", "Title + transcript"});
    private boolean comparisonTranscript = true;
    private boolean includeTranscript() { return searchMode.getSelectedIndex() == 1; }
    private String comparisonQuery = "";
    private final JLabel status = new JLabel(" ");
    private final CardLayout searchCards = new CardLayout();
    private final JPanel searchBody = new JPanel(searchCards);
    private final JLabel emptyMessage = new JLabel("", SwingConstants.CENTER);
    private final DefaultListModel<String> historyModel = new DefaultListModel<>();
    private final JList<String> recent = new JList<>(historyModel);
    private final JLabel historyHeading = new JLabel();
    private final JButton clear = button("Clear history");
    private final JTextArea comparisonInfo = textArea(14);
    private final JTextArea comparisonDetails = textArea(13);
    private final JLabel buildTime = new JLabel();
    private final JLabel scanTime = new JLabel();
    private final JLabel indexedTime = new JLabel();
    private final JButton compare = button("Run comparison");
    private final ButtonGroup navigationGroup = new ButtonGroup();
    private final JPanel navigation = new JPanel(new FlowLayout(FlowLayout.LEFT, 5, 0));
    private final DefaultTableModel comparisonModel = new DefaultTableModel(
            new String[]{"Rank", "Title", "Score", "Matched terms"}, 0) {
        public boolean isCellEditable(int row, int column) { return false; }
    };
    private JSplitPane split;
    private String submittedQuery = "";
    private String summary = "";
    private DashboardSearch lastSearch;
    private int stateVersion;
    private SwingWorker<AlgorithmComparison, Void> comparisonWorker;
    private final Timer confirmationTimer = new Timer(3200, e -> status.setText(summary));

    public static void main(String[] args) {
        // Loading and the one-time index build occur before entering Swing's event thread.
        LocalStore store = new LocalStore(Paths.get(System.getProperty("freshfeed.dataDir", "data"), "freshfeed.properties"));
        try {
            LocalStore.State state = store.load();
            boolean realCatalog = "real".equals(System.getProperty("freshfeed.catalog", "sample"));
            SearchEngine engine = new SearchEngine(realCatalog
                    ? RealVideos.load(Paths.get("catalogs", "real-videos.json")) : SampleVideos.load());
            SwingUtilities.invokeLater(() -> {
                AppTheme.install(state.dark);
                new FreshFeedApp(engine, store, state).open();
            });
        } catch (IOException exception) {
            SwingUtilities.invokeLater(() -> JOptionPane.showMessageDialog(null,
                    exception.getMessage() + "\nThe file has been preserved. Fix or rename it before restarting.",
                    "FreshFeed could not load local data", JOptionPane.ERROR_MESSAGE));
        }
    }

    private FreshFeedApp(SearchEngine engine, LocalStore store, LocalStore.State preferences) {
        this.engine = engine; this.store = store; this.preferences = preferences;
        suggestions = new SuggestionIndex(engine.getVideos());
        searchMode.setSelectedIndex(1);
        theme.setSelectedItem(preferences.dark ? "Dark" : "Light");
        confirmationTimer.setRepeats(false);
    }

    private static JButton button(String text) {
        JButton button = new JButton(text);
        button.setMargin(new Insets(9, 14, 9, 14));
        return button;
    }

    private static JTextArea textArea(int size) {
        JTextArea area = new JTextArea();
        area.setEditable(false); area.setLineWrap(true); area.setWrapStyleWord(true);
        area.setFont(new Font("SansSerif", Font.PLAIN, size));
        area.setOpaque(false);
        return area;
    }

    private static JPanel panel(int padding) {
        JPanel panel = new JPanel(new BorderLayout(12, 12));
        panel.setBorder(new EmptyBorder(padding, padding, padding, padding));
        return panel;
    }

    private void open() {
        frame.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        if ("real".equals(System.getProperty("freshfeed.catalog"))) frame.setTitle("FreshFeed - Real-video demo");
        JPanel root = new JPanel(new BorderLayout());
        root.add(header(), BorderLayout.NORTH);
        content.add(homePage(), "Home");
        content.add(searchPage(), "Search");
        content.add(historyPage(), "Watch history");
        content.add(comparisonPage(), "Algorithm comparison");
        root.add(content);
        user.addActionListener(e -> refresh());
        theme.addActionListener(e -> switchTheme());
        results.addListSelectionListener(e -> { if (!e.getValueIsAdjusting()) showSelected(); });
        watch.addActionListener(e -> markWatched());
        clear.addActionListener(e -> {
            preferences.history.clearUser(currentUser());
            boolean saved = save(); refresh();
            if (saved) confirm("History cleared for " + currentUser() + ".");
        });
        frame.setContentPane(root);
        frame.setMinimumSize(new Dimension(1000, 620));
        frame.setSize(1180, 720); frame.setLocationRelativeTo(null);
        refresh(); frame.setVisible(true);
        SwingUtilities.invokeLater(() -> { split.setDividerLocation(0.5);  });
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
        for (String name : new String[]{"Search", "Watch history", "Algorithm comparison"}) {
            JToggleButton tab = new JToggleButton(name.equals("Watch history") ? "Watch History" : name.equals("Algorithm comparison") ? "Algorithm Comparison" : name);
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
        theme.setToolTipText("Theme â€” saved on this computer");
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
        suggestionPopup.setVisible(false);
        if (name.equals("Home")) clearSearch();
        if (name.equals("Browse categories")) {
            browsing = true; submittedQuery = ""; query.setText(""); selectedCategory = CategoryResults.ALL; refresh();
        }
        pages.show(content, name.equals("Browse categories") ? "Search" : name);
        navigation.setVisible(true);
        navigationGroup.clearSelection();
        java.util.Enumeration<AbstractButton> tabs = navigationGroup.getElements();
        while (tabs.hasMoreElements()) {
            AbstractButton tab = tabs.nextElement();
            tab.setSelected(name.equals(tab.getActionCommand()));
        }
        if (name.equals("Search")) query.requestFocusInWindow();
        if (name.equals("Algorithm comparison")) runComparison();
    }

    private JPanel homePage() {
        JPanel page = panel(32);
        JPanel welcome = new JPanel(new GridLayout(0, 1, 0, 18));
        JLabel heading = new JLabel("Welcome to FreshFeed");
        heading.setFont(new Font("SansSerif", Font.BOLD, 30));
        welcome.add(heading);
        welcome.add(new JLabel("Explore the catalog by topic."));
        JButton browse = button("Browse by topic");
        browse.addActionListener(e -> openPage("Browse categories"));
        welcome.add(browse);
        JPanel left = new JPanel(new GridBagLayout());
        left.add(welcome);
        JPanel right = panel(12);
        homeHeading.setFont(new Font("SansSerif", Font.BOLD, 23));
        right.add(homeHeading, BorderLayout.NORTH);
        homeCards.setLayout(new BoxLayout(homeCards, BoxLayout.Y_AXIS));
        homeScroll.setHorizontalScrollBarPolicy(ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER);
        homeScroll.getVerticalScrollBar().setUnitIncrement(18);
        right.add(homeScroll);
        JButton clear = button("Clear dismissed choices");
        clear.addActionListener(e -> {
            preferences.dismissed(currentUser()).clear();
            save(); refreshHome();
        });
        right.add(clear, BorderLayout.SOUTH);
        JPanel columns = new JPanel(new GridLayout(1, 2, 24, 0));
        columns.add(left); columns.add(right); page.add(columns);
        return page;
    }

    private void refreshHome() {
        SearchEngine.HomeFeed feed = engine.homeRecommendations(currentUser(), preferences.history, preferences.dismissed(currentUser()));
        homeHeading.setText(feed.explore ? "Explore videos" : "Recommended for you");
        homeCards.removeAll();
        for (SearchEngine.HomeCard suggestion : feed.cards) {
            JPanel card = panel(12);
            JTextArea name = textArea(15);
            name.setFont(name.getFont().deriveFont(Font.BOLD));
            name.setText(suggestion.video.getTitle()); name.setRows(2); name.setCaretPosition(0);
            name.setToolTipText(suggestion.video.getTitle());
            JTextArea reason = textArea(12);
            reason.setText(suggestion.reason); reason.setRows(2); reason.setCaretPosition(0);
            reason.setToolTipText(suggestion.reason);
            card.add(name, BorderLayout.NORTH); card.add(reason);
            JButton view = button("View video");
            view.addActionListener(e -> showHomeVideo(suggestion.video));
            JPanel actions = new JPanel(new FlowLayout(FlowLayout.LEFT));
            JButton dismiss = button("Not interested");
            dismiss.addActionListener(e -> {
                preferences.dismissed(currentUser()).add(suggestion.video.getContentGroupId());
                save(); refreshHome();
            });
            actions.add(view); actions.add(dismiss);
            card.add(actions, BorderLayout.SOUTH);
            card.setMaximumSize(new Dimension(Integer.MAX_VALUE, 180));
            homeCards.add(card);
            homeCards.add(Box.createVerticalStrut(8));
        }
        if (feed.cards.isEmpty()) homeCards.add(new JLabel("No eligible recommendations."));
        homeCards.revalidate(); homeCards.repaint();
        SwingUtilities.invokeLater(() -> homeScroll.getVerticalScrollBar().setValue(0));
    }

    /** Viewing a suggestion is read-only; only this explicit button records a watch. */
    private void showHomeVideo(Video video) {
        JDialog dialog = new JDialog(frame, "Recommended video", true);
        JPanel body = panel(18);
        JTextArea heading = textArea(20); heading.setText(video.getTitle());
        body.add(heading, BorderLayout.NORTH);
        JEditorPane preview = new JEditorPane("text/html", "<html><body>"
                + MatchText.sourceLink(video, "", true) + "<p>"
                + MatchText.escape(video.getDisplayTranscript()) + "</p></body></html>");
        preview.setEditable(false);
        preview.putClientProperty(JEditorPane.HONOR_DISPLAY_PROPERTIES, Boolean.TRUE);
        preview.addHyperlinkListener(e -> {
            if (e.getEventType() == javax.swing.event.HyperlinkEvent.EventType.ACTIVATED) {
                try { Desktop.getDesktop().browse(e.getURL().toURI()); }
                catch (Exception exception) { JOptionPane.showMessageDialog(dialog, "Open in your browser: " + e.getURL()); }
            }
        });
        preview.setCaretPosition(0); body.add(new JScrollPane(preview));
        JButton mark = button("Mark as watched");
        mark.addActionListener(e -> {
            engine.markWatched(currentUser(), video.getId(), preferences.history);
            save(); refresh(); dialog.dispose();
        });
        body.add(mark, BorderLayout.SOUTH);
        dialog.add(body); dialog.setSize(700, 550); dialog.setLocationRelativeTo(frame);
        dialog.setDefaultCloseOperation(JDialog.DISPOSE_ON_CLOSE); dialog.setVisible(true);
    }

    private JPanel searchPage() {
        JPanel page = panel(20);
        JPanel search = new JPanel(new BorderLayout(12, 12));
        query.setFont(new Font("SansSerif", Font.PLAIN, 18));
        query.setMargin(new Insets(6, 12, 6, 12));
        query.putClientProperty("FlatLaf.style", "focusWidth: 1; innerFocusWidth: 0");
        query.putClientProperty("JTextField.placeholderText", "Search titles and transcripts");
        query.getAccessibleContext().setAccessibleName("Search titles and transcripts");
        JButton submit = button("Search"); submit.putClientProperty("JButton.buttonType", "roundRect");
        submit.putClientProperty("FlatLaf.style", "focusWidth: 1; innerFocusWidth: 0");
        int searchHeight = com.formdev.flatlaf.util.UIScale.scale(42);
        query.setPreferredSize(new Dimension(query.getPreferredSize().width, searchHeight));
        submit.setPreferredSize(new Dimension(com.formdev.flatlaf.util.UIScale.scale(100), searchHeight));
        submit.addActionListener(e -> submitSearch());
        query.addActionListener(e -> {
            if (suggestionPopup.isVisible() && suggestionList.getSelectedIndex() >= 0) chooseSuggestion();
            else submitSearch();
        });
        installSuggestions();
        search.add(query); search.add(submit, BorderLayout.EAST);
        JPanel summaryRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0));
        hiddenReposts.setContentAreaFilled(false);
        hiddenReposts.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        hiddenReposts.addActionListener(e -> showHiddenReposts());
        searchMode.getAccessibleContext().setAccessibleName("Search mode");
        searchMode.addActionListener(e -> { comparisonTranscript = includeTranscript(); refresh(); });

        summaryRow.add(status); summaryRow.add(hiddenReposts);
        category.setRenderer(new DefaultListCellRenderer() {
            public Component getListCellRendererComponent(JList<?> list, Object value, int index, boolean selected, boolean focused) {
                JLabel label = (JLabel) super.getListCellRendererComponent(list, value, index, selected, focused);
                label.setText(value == null ? "All" : value + " (" + (categoryResults == null ? 0 : categoryResults.count(value.toString())) + ")");
                return label;
            }
        });
        category.getAccessibleContext().setAccessibleName("Category across all eligible matches");
        category.addActionListener(e -> {
            if (updatingCategories || category.getSelectedItem() == null) return;
            selectedCategory = (String) category.getSelectedItem();
            if (!browsing) comparisonCategory = selectedCategory;
            confirmationTimer.stop(); invalidateComparison(); displayResults();
            describeComparison("Run a comparison for the last submitted search and category.");
        });
        JPanel categoryRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0));
        categoryRow.add(searchMode);
        categoryRow.add(new JLabel("Topic")); categoryRow.add(category);
        categoryRow.add(includeWatchedControl);
        includeWatchedControl.addActionListener(e -> { preferences.includeWatched = includeWatchedControl.isSelected(); save(); refresh(); });
        category.setToolTipText("Counts include all eligible videos; topics can overlap.");
        JPanel filters = new JPanel(new GridLayout(0, 1, 0, 8));
        filters.add(categoryRow); filters.add(summaryRow);
        search.add(filters, BorderLayout.SOUTH); page.add(search, BorderLayout.NORTH);
        results.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        results.setFixedCellHeight(104);
        // A fixed preferred width avoids rendering every off-screen row just to measure it.
        results.setFixedCellWidth(420);
        results.setCellRenderer(new ResultRenderer());
        results.getAccessibleContext().setAccessibleName("Search results");
        JScrollPane resultScroll = new JScrollPane(results);
        resultScroll.setMinimumSize(new Dimension(320, 150));
        JPanel detail = panel(18);
        JPanel heading = new JPanel(new BorderLayout(12, 8));
        title.setFont(new Font("SansSerif", Font.BOLD, 20)); title.setRows(2);
        heading.add(title);
        JPanel action = new JPanel(new BorderLayout()); action.add(watch, BorderLayout.NORTH);
        heading.add(action, BorderLayout.EAST); detail.add(heading, BorderLayout.NORTH);
        transcript.setEditable(false);
        transcript.addHyperlinkListener(event -> {
            if (event.getEventType() == javax.swing.event.HyperlinkEvent.EventType.ACTIVATED) {
                try { Desktop.getDesktop().browse(event.getURL().toURI()); }
                catch (Exception exception) { JOptionPane.showMessageDialog(frame, "Open the source URL in your browser: " + event.getURL()); }
            }
        });
        transcript.putClientProperty(JEditorPane.HONOR_DISPLAY_PROPERTIES, Boolean.TRUE);
        transcript.getAccessibleContext().setAccessibleName("Selected video description and full transcript");
        JPanel reading = new JPanel(new BorderLayout(0, 10));
        reading.add(new JScrollPane(transcript)); detail.add(reading);
        detail.setMinimumSize(new Dimension(350, 150));
        split = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT, resultScroll, detail);
        split.setResizeWeight(0.5); split.setContinuousLayout(true); split.setBorder(null);
        searchBody.add(split, "results"); searchBody.add(emptyMessage, "empty");
        page.add(searchBody); return page;
    }

    private JPanel historyPage() {
        JPanel page = panel(24);
        JPanel heading = new JPanel(new BorderLayout());
        historyHeading.setFont(new Font("SansSerif", Font.BOLD, 23));
        heading.add(historyHeading); heading.add(clear, BorderLayout.EAST); page.add(heading, BorderLayout.NORTH);
        recent.setFixedCellHeight(60);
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

    private JPanel comparisonPage() {
        JPanel page = panel(24);
        JPanel top = new JPanel(new BorderLayout(12, 16));
        JPanel heading = new JPanel(new BorderLayout());
        JLabel label = new JLabel("Algorithm comparison"); label.setFont(new Font("SansSerif", Font.BOLD, 23));
        heading.add(label); heading.add(compare, BorderLayout.EAST); top.add(heading, BorderLayout.NORTH);
        JPanel metrics = new JPanel(new GridLayout(1, 3, 12, 0));
        for (JLabel metric : new JLabel[]{buildTime, scanTime, indexedTime}) {
            metric.setBorder(new EmptyBorder(12, 14, 12, 14)); metrics.add(metric);
        }
        top.add(metrics);
        comparisonInfo.setRows(3);
        top.add(new JScrollPane(comparisonInfo), BorderLayout.SOUTH);
        page.add(top, BorderLayout.NORTH);
        JTable table = new JTable(comparisonModel) {
            public void tableChanged(javax.swing.event.TableModelEvent event) {
                super.tableChanged(event);
                if (getColumnModel() == null) return;
                for (int i = 0; i < getColumnCount(); i++) {
                    String name = getColumnName(i);
                    getColumnModel().getColumn(i).setPreferredWidth(name.equals("Title") ? 600 : name.contains("video") ? 300 : 90);
                }
            }
        };
        table.setRowHeight(32);
        page.add(new JScrollPane(table));
        JPanel footer = new JPanel(new BorderLayout(8, 8));
        JTextArea note = textArea(13);
        note.setText("Rank: distinct matched query terms descending, score descending, then video ID ascending.\nSingle run per method; timings vary and are not a benchmark.");
        footer.add(note, BorderLayout.NORTH);
        JPanel details = new JPanel(new BorderLayout(6, 6));
        JToggleButton toggle = new JToggleButton("Details");
        comparisonDetails.setRows(5);
        JScrollPane detailScroll = new JScrollPane(comparisonDetails); detailScroll.setVisible(false);
        toggle.addActionListener(e -> { detailScroll.setVisible(toggle.isSelected()); page.revalidate(); });
        details.add(toggle, BorderLayout.NORTH); details.add(detailScroll);
        footer.add(details); page.add(footer, BorderLayout.SOUTH);
        compare.addActionListener(e -> runComparison()); return page;
    }

    private void installSuggestions() {
        suggestionPopup.setFocusable(false);
        suggestionPopup.setLayout(new BorderLayout());
        suggestionList.setFocusable(false); suggestionList.setFixedCellHeight(30);
        suggestionList.setCellRenderer(new DefaultListCellRenderer() {
            public Component getListCellRendererComponent(JList<?> list, Object value, int index, boolean selected, boolean focused) {
                JLabel label = (JLabel) super.getListCellRendererComponent(list, value, index, selected, focused);
                label.setBorder(new EmptyBorder(3, 12, 3, 12)); return label;
            }
        });
        suggestionList.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        suggestionList.getAccessibleContext().setAccessibleName("Catalog search suggestions");
        suggestionPopup.add(suggestionList);
        suggestionList.addMouseListener(new java.awt.event.MouseAdapter() {
            public void mousePressed(java.awt.event.MouseEvent event) {
                int index = suggestionList.locationToIndex(event.getPoint());
                if (index >= 0 && suggestionList.getCellBounds(index, index).contains(event.getPoint())) {
                    suggestionList.setSelectedIndex(index); chooseSuggestion();
                }
            }
        });
        query.getDocument().addDocumentListener(new javax.swing.event.DocumentListener() {
            public void insertUpdate(javax.swing.event.DocumentEvent e) { showSuggestions(); }
            public void removeUpdate(javax.swing.event.DocumentEvent e) { showSuggestions(); }
            public void changedUpdate(javax.swing.event.DocumentEvent e) { showSuggestions(); }
        });
        query.addKeyListener(new java.awt.event.KeyAdapter() {
            public void keyPressed(java.awt.event.KeyEvent e) {
                if (e.getKeyCode() == java.awt.event.KeyEvent.VK_ESCAPE) suggestionPopup.setVisible(false);
                if (suggestionPopup.isVisible() && (e.getKeyCode() == java.awt.event.KeyEvent.VK_DOWN
                        || e.getKeyCode() == java.awt.event.KeyEvent.VK_UP)) {
                    int step = e.getKeyCode() == java.awt.event.KeyEvent.VK_DOWN ? 1 : -1;
                    int next = Math.max(0, Math.min(suggestionModel.size() - 1, suggestionList.getSelectedIndex() + step));
                    suggestionList.setSelectedIndex(next); e.consume();
                }
            }
        });
    }

    private void showSuggestions() {
        if (suppressSuggestions || !query.isShowing() || !query.isFocusOwner()) return;
        suggestionModel.clear();
        for (String phrase : suggestions.suggest(query.getText())) suggestionModel.addElement(phrase);
        suggestionList.clearSelection();
        if (suggestionModel.isEmpty()) { suggestionPopup.setVisible(false); return; }
        suggestionList.setPreferredSize(new Dimension(query.getWidth() - 4, 30 * suggestionModel.size()));
        suggestionPopup.pack();
        if (!suggestionPopup.isVisible()) suggestionPopup.show(query, 0, query.getHeight());
    }

    private void chooseSuggestion() {
        String phrase = suggestionList.getSelectedValue();
        if (phrase == null) return;
        suppressSuggestions = true; query.setText(phrase); suppressSuggestions = false;
        suggestionPopup.setVisible(false); submitSearch();
    }

    private void submitSearch() {
        suggestionPopup.setVisible(false); browsing = false; selectedCategory = CategoryResults.ALL;
        comparisonCategory = CategoryResults.ALL;
        submittedQuery = query.getText(); comparisonQuery = submittedQuery; comparisonTranscript = includeTranscript(); refresh();
    }

    private void clearSearch() {
        suppressSuggestions = true; query.setText(""); suppressSuggestions = false;
        browsing = false; submittedQuery = ""; selectedCategory = CategoryResults.ALL; refresh();
    }
    private String currentUser() { return (String) user.getSelectedItem(); }

    private void refresh() {
        includeWatchedControl.setSelected(preferences.includeWatched);
        confirmationTimer.stop(); invalidateComparison();
        lastSearch = browsing ? new DashboardSearch(engine.browse(currentUser(), preferences.history, preferences.includeWatched))
                : new DashboardSearch(engine, submittedQuery, currentUser(), preferences.history,
                preferences.includeWatched, Integer.MAX_VALUE, includeTranscript());
        categoryResults = new CategoryResults(lastSearch.results);
        updatingCategories = true; category.removeAllItems();
        for (String label : categoryResults.choices()) category.addItem(label);
        if (!categoryResults.choices().contains(selectedCategory)) selectedCategory = CategoryResults.ALL;
        category.setSelectedItem(selectedCategory); updatingCategories = false;
        category.setEnabled(lastSearch.results.size() > 0);
        displayResults();
        historyHeading.setText(currentUser() + "'s watch history"); historyModel.clear();
        ArrayList<String> titles = preferences.history.getTitles(currentUser());
        for (int i = 0; i < titles.size(); i++) historyModel.addElement(String.format("%02d   %s", i + 1, titles.get(i)));
        if (titles.isEmpty()) historyModel.addElement("No watched videos yet.");
        clear.setEnabled(!titles.isEmpty()); refreshHome();
        describeComparison("Run a comparison for the last submitted search and category.");
    }

    private void displayResults() {
        results.clearSelection(); resultModel.clear();
        for (SearchResult result : categoryResults.select(selectedCategory)) resultModel.addElement(result);
        int count = resultModel.size();
        summary = (browsing ? "Browsing · " : "") + count + (count == 1 ? " result" : " results");
        visibleReposts.clear();
        for (SearchEngine.Repost repost : lastSearch.reposts)
            if (CategoryResults.accepts(repost.winner.getVideo(), selectedCategory)) visibleReposts.add(repost);
        hiddenReposts.setVisible(!visibleReposts.isEmpty());
        hiddenReposts.setText(visibleReposts.size() + (visibleReposts.size() == 1
                ? " repeated upload hidden" : " repeated uploads hidden"));
        if (lastSearch.watched > 0) summary += "  \u00b7  " + lastSearch.watched + " watched hidden across all categories";
        status.setText(count == 0 ? " " : summary);
        if (count > 0) {
            searchCards.show(searchBody, "results"); results.setSelectedIndex(0);
        } else {
            String message = !browsing && Tokenizer.tokenize(submittedQuery).isEmpty() ? "Enter a more specific keyword or word prefix; common words such as how, to and a are ignored."
                    : lastSearch.matching == 0 ? "No matching videos. Try different words from a title or transcript."
                    : "These videos were recently watched. Include them in Settings or clear your history.";
            emptyMessage.setText(message); searchCards.show(searchBody, "empty"); showSelected();
        }
    }

    private void showHiddenReposts() {
        if (lastSearch == null || visibleReposts.isEmpty()) return;
        JDialog dialog = new JDialog(frame, "Hidden reposts", true);
        dialog.setDefaultCloseOperation(JDialog.DISPOSE_ON_CLOSE);
        JTabbedPane pairs = new JTabbedPane();
        for (SearchEngine.Repost repost : visibleReposts) {
            JPanel pair = panel(16);
            JTextArea explanation = textArea(14);
            explanation.setText("Content group: " + repost.winner.getVideo().getContentGroupId()
                    + "\n" + repost.reason());
            pair.add(explanation, BorderLayout.NORTH);
            JPanel columns = new JPanel(new GridLayout(1, 2, 16, 0));
            columns.add(repostPreview("Hidden upload", repost.hidden));
            columns.add(repostPreview("Group winner", repost.winner));
            pair.add(columns);
            pairs.addTab("Hidden #" + repost.hidden.getVideo().getId(), pair);
        }
        dialog.add(pairs); dialog.setSize(840, 480); dialog.setLocationRelativeTo(frame);
        dialog.setVisible(true);
    }

    private JPanel repostPreview(String label, SearchResult result) {
        JPanel column = panel(8);
        JTextArea heading = textArea(15);
        heading.setText(label + ": " + result.getVideo().getTitle()
                + "\nVideo ID: " + result.getVideo().getId() + " | Relevance score: " + result.getScore());
        column.add(heading, BorderLayout.NORTH);
        JTextArea preview = textArea(15);
        preview.setText(result.getVideo().getDisplayTranscript()); preview.setCaretPosition(0);
        column.add(new JScrollPane(preview));
        return column;
    }

    private String captionDetails(Video video) {
        if (browsing) return "<p>Browse categories: select a search query to find matching captions.</p>";
        if (!includeTranscript()) return "<p>Title-only search; transcript matching is disabled.</p>";
        StringBuilder html = new StringBuilder();
        ArrayList<Video.Caption> matches = video.matchingCaptions(submittedQuery);
        if (!matches.isEmpty()) {
            html.append(video.getSourceUrl().isEmpty()
                    ? "<p><b>Matching sample captions (fictional demo timings)</b></p>"
                    : "<p><b>Matching source captions</b></p>");
            for (Video.Caption caption : matches)
                html.append("<p>").append(MatchText.captionLink(video, caption)).append(" &#8212; &ldquo;")
                        .append(MatchText.highlight(caption.text, submittedQuery)).append("&rdquo;</p>");
        } else if (!Tokenizer.matchingRanges(video.getTranscript(), submittedQuery).isEmpty()) {
            html.append("<p><b>Timestamp unavailable</b><br>")
                    .append(MatchText.highlight(MatchText.excerpt(video.getTranscript(), submittedQuery), submittedQuery))
                    .append("</p>");
        }
        return html.append("<hr>").toString();
    }

    private void showSelected() {
        SearchResult selected = results.getSelectedValue(); watch.setEnabled(selected != null);
        if (selected == null) { title.setText(""); transcript.setText(""); return; }
        Video video = selected.getVideo(); title.setText(video.getTitle()); title.setCaretPosition(0);
        transcript.setText("<html><body style='font-family:SansSerif;font-size:15pt;margin:16px;color:"
                + AppTheme.hex(AppTheme.foreground()) + ";background-color:" + AppTheme.hex(AppTheme.surface()) + "'>"
                + "<div style='font-size:10pt'>DESCRIPTION</div><p>" + MatchText.escape(video.getDescription())
                + "</p>" + MatchText.sourceLink(video, submittedQuery, includeTranscript()) + captionDetails(video) + "<div style='font-size:10pt'>FULL TRANSCRIPT</div><p>"
                 + MatchText.highlight(video.getDisplayTranscript(), includeTranscript() ? submittedQuery : "") + "</p></body></html>");
        transcript.setCaretPosition(0);
    }

    private void markWatched() {
        SearchResult selected = results.getSelectedValue();
        if (selected == null) return;
        engine.markWatched(currentUser(), selected.getVideo().getId(), preferences.history);
        boolean saved = save(); refresh();
        if (saved) confirm(preferences.history.getWindowSize() == 0
                ? "History is disabled in Settings; this watch was not retained."
                : "Marked as watched for " + currentUser() + ".");
    }

    private void confirm(String message) { status.setText(message); confirmationTimer.restart(); }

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
        int divider = split.getDividerLocation();
        preferences.dark = dark;
        AppTheme.install(preferences.dark); FlatLaf.updateUI();
        suggestionPopup.setVisible(false);
        SwingUtilities.updateComponentTreeUI(suggestionPopup);
        results.repaint(); recent.repaint(); showSelected();
        split.setDividerLocation(divider); save();
        // No search, model reset, or selection change: draft and submitted query stay intact.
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
        JSpinner window = new JSpinner(new SpinnerNumberModel(preferences.history.getWindowSize(), 0, 1000, 1));
        JCheckBox include = new JCheckBox("Include recently watched videos", preferences.includeWatched);
        JPanel fields = new JPanel(new GridLayout(0, 1, 8, 8));
        fields.add(new JLabel("Search and Browse show all eligible results. Home shows up to five."));
        fields.add(new JLabel("Remember last ... watched videos")); fields.add(window);
        fields.add(new JLabel("The history limit applies to all users. Zero disables history.")); fields.add(include);
        while (JOptionPane.showConfirmDialog(frame, fields, "Settings", JOptionPane.OK_CANCEL_OPTION,
                JOptionPane.PLAIN_MESSAGE) == JOptionPane.OK_OPTION) {
            try { window.commitEdit(); }
            catch (ParseException exception) { JOptionPane.showMessageDialog(frame, "Enter whole numbers from 0 to 1000."); continue; }
            preferences.history.resizeWindow((Integer) window.getValue()); preferences.includeWatched = include.isSelected();
            save(); refresh(); break;
        }
    }

    private void invalidateComparison() {
        stateVersion++;
        if (comparisonWorker != null) comparisonWorker.cancel(true);
        compare.setEnabled(true); comparisonModel.setRowCount(0);
        buildTime.setText(metric("INDEX BUILD - ONCE", engine.getIndexBuildNanos()));
        scanTime.setText("Full scan: not measured"); indexedTime.setText("Inverted index: not measured");
    }

    private static String metric(String label, long nanos) {
        return String.format(java.util.Locale.ROOT, "<html>%s<br><span style='font-size:23pt'><b>%.3f ms</b></span></html>", label, nanos / 1_000_000.0);
    }

    private void describeComparison(String outcome) {
        comparisonInfo.setText(outcome + "\nQuery: \"" + comparisonQuery + "\" | Mode: "
                + (comparisonTranscript ? "Title + transcript" : "Title only"));
        comparisonDetails.setText("Catalog: " + engine.getCatalogSize() + " videos | Profile: " + currentUser()
                + " | Topic: " + comparisonCategory + " | History limit: " + preferences.history.getWindowSize()
                + " | Show watched: " + preferences.includeWatched
                + "\nQuery times include tokenization, scoring, history/group filtering, heap ranking and topic filtering; exclude UI, I/O and index build."
                + "\nIndex build: one-time startup measurement, excluding catalog loading. System.nanoTime runs off the Swing thread; full scan runs first. JVM warm-up and scheduling affect times."
                + "\nScore: +3 per distinct query term in title, +1 in transcript. Prefix matching; stop words ignored; no synonyms.");
        comparisonInfo.setCaretPosition(0); comparisonDetails.setCaretPosition(0);
    }

    private void runComparison() {
        if (Tokenizer.tokenize(comparisonQuery).isEmpty()) { describeComparison("Submit a search on the Search screen first."); return; }
        invalidateComparison();
        final int version = stateVersion;
        final String text = comparisonQuery, activeUser = currentUser();
        final int limit = Integer.MAX_VALUE;
        final String categorySnapshot = comparisonCategory;
        final boolean include = preferences.includeWatched;
        final boolean transcriptMode = comparisonTranscript;
        final WatchHistory snapshot = preferences.history.copy();
        describeComparison("Comparing the ordered final results..."); compare.setEnabled(false);
        comparisonWorker = new SwingWorker<AlgorithmComparison, Void>() {
            protected AlgorithmComparison doInBackground() {
                return new AlgorithmComparison(engine, text, activeUser, snapshot, include, limit, transcriptMode, categorySnapshot);
            }
            protected void done() {
                if (isCancelled() || version != stateVersion) return;
                compare.setEnabled(true);
                try {
                    AlgorithmComparison measured = get();
                    scanTime.setText(metric("FULL SCAN - QUERY", measured.baselineNanos));
                    indexedTime.setText(metric("INVERTED INDEX - QUERY", measured.indexedNanos));
                    describeComparison(measured.identical ? "Same videos, scores, and order"
                            : "Mismatch: differing positions, videos or scores shown below.");
                    comparisonInfo.append("\nFinal results: " + measured.indexed.size()
                            + (measured.identical ? "" : " indexed / " + measured.baseline.size() + " full scan"));
                    comparisonDetails.append("\nFull scan records checked: " + measured.recordsChecked
                            + " | Indexed candidates: " + measured.indexedCandidates + " | Indexed words: " + measured.indexedWords);
                    comparisonModel.setColumnIdentifiers(measured.identical
                            ? new String[]{"Rank", "Title", "Score", "Matched terms"}
                            : new String[]{"Position", "Full scan video", "Score", "Matched terms", "Indexed video", "Score", "Matched terms", "Difference"});
                    for (int i = 0; i < Math.max(measured.baseline.size(), measured.indexed.size()); i++) {
                        SearchResult a = i < measured.baseline.size() ? measured.baseline.get(i) : null;
                        SearchResult b = i < measured.indexed.size() ? measured.indexed.get(i) : null;
                        if (measured.identical) comparisonModel.addRow(new Object[]{i+1, b.getVideo().getTitle(), b.getScore(), b.getMatchedTerms() + "/" + Tokenizer.tokenize(text).size()});
                        else {
                            String difference = a == null || b == null ? "Missing result"
                                    : a.getVideo().getId() != b.getVideo().getId() ? "Video / position differs"
                                    : a.getScore() != b.getScore() ? "Score differs" : "Same";
                            comparisonModel.addRow(new Object[]{i+1,
                                    a == null ? "-" : a.getVideo().getTitle() + " (#" + a.getVideo().getId() + ")", a == null ? "-" : a.getScore(), a == null ? "-" : a.getMatchedTerms() + "/" + Tokenizer.tokenize(text).size(),
                                    b == null ? "-" : b.getVideo().getTitle() + " (#" + b.getVideo().getId() + ")", b == null ? "-" : b.getScore(), b == null ? "-" : b.getMatchedTerms() + "/" + Tokenizer.tokenize(text).size(), difference});
                        }
                    }
                } catch (CancellationException ignored) {
                    // A new search/user/history/settings change owns the screen now.
                } catch (InterruptedException exception) {
                    Thread.currentThread().interrupt();
                } catch (ExecutionException exception) { describeComparison("Comparison failed: " + exception.getCause().getMessage()); }
            }
        };
        comparisonWorker.execute();
    }

    /** Reserve room for bold highlights; never split a Unicode code point. Full text stays in details. */
    private static String fitPreview(String text, JLabel label, int available) {
        String line = text.replaceAll("\\s+", " ");
        FontMetrics metrics = label.getFontMetrics(label.getFont().deriveFont(Font.BOLD));
        int width = Math.max(20, available);
        if (metrics.stringWidth(line) <= width) return line;
        int end = line.length();
        while (end > 0 && metrics.stringWidth(line.substring(0, end) + "…") > width)
            end = line.offsetByCodePoints(end, -1);
        return line.substring(0, end).trim() + "…";
    }

    private class ResultRenderer extends JPanel implements ListCellRenderer<SearchResult> {
        private final JLabel name = new JLabel();
        private final JLabel badge = new JLabel();
        private final JLabel excerpt = new JLabel();

        ResultRenderer() {
            setLayout(new BorderLayout(0, 8));
            name.setFont(new Font("SansSerif", Font.BOLD, 16));
            badge.setFont(new Font("SansSerif", Font.BOLD, 12));
            JPanel top = new JPanel(new BorderLayout(0, 5)); top.setOpaque(false);
            top.add(name, BorderLayout.NORTH); top.add(badge);
            add(top, BorderLayout.NORTH); add(excerpt);
        }

        public Component getListCellRendererComponent(JList<? extends SearchResult> list, SearchResult result,
                int index, boolean selected, boolean focused) {
            Video video = result.getVideo();
            setBackground(selected ? list.getSelectionBackground() : AppTheme.surface());
            setBorder(BorderFactory.createCompoundBorder(BorderFactory.createMatteBorder(0, selected || focused ? 3 : 1, 1, 0,
                    selected || focused ? AppTheme.accent() : AppTheme.border()), new EmptyBorder(13, 16, 13, 16)));
            Color foreground = selected ? list.getSelectionForeground() : AppTheme.foreground();
            name.setForeground(foreground); excerpt.setForeground(selected ? foreground : AppTheme.muted());
            badge.setForeground(selected ? foreground : AppTheme.accent());
            name.setText("<html>" + MatchText.highlight(fitPreview(video.getTitle(), name, list.getWidth() - 65), submittedQuery) + "</html>");
            String source = DashboardSearch.matchSource(video, submittedQuery, includeTranscript());
            badge.setText(browsing ? String.join(" · ", video.getCategories()) : source.equals("Both") ? "Title match  ·  Transcript match" : source + " match");
            String preview = MatchText.excerpt(video.getSearchableTranscript(), includeTranscript() ? submittedQuery : "");
            excerpt.setText("<html>" + MatchText.highlight(fitPreview(preview, excerpt, list.getWidth() - 65),
                    includeTranscript() ? submittedQuery : "") + "</html>");
            setToolTipText(video.getTitle());
            getAccessibleContext().setAccessibleName(video.getTitle() + ". " + badge.getText());
            return this;
        }
    }
}
