import javax.swing.*;
import javax.swing.table.DefaultTableModel;
import java.awt.*;
import java.util.*;
import java.util.List;
import java.util.function.Predicate;

/** Inspectable local rankings; restores are scoped to the current submitted search. */
public class LiveComparisonPanel extends JPanel {
    private final JLabel summary = new JLabel("Submit a YouTube search first.");
    private final DefaultTableModel rows = model("Title", "Channel", "Score", "Relevance rank", "FreshFeed rank");
    private final JTable table = new JTable(rows);
    private final JButton hidden = new JButton("Inspect possible reposts");
    private final JTextArea filtered = new JTextArea(4, 30);
    private final HashSet<String> restored = new HashSet<>();
    private List<YouTubeClient.Item> candidates = new ArrayList<>();
    private String query = "";
    private Predicate<String> watched = id -> false;
    private boolean hide;
    private LiveRanking ranking;
    public LiveComparisonPanel() {
        setLayout(new BorderLayout(10, 12)); setBorder(BorderFactory.createEmptyBorder(18,18,18,18));
        JPanel top = new JPanel(new BorderLayout()); top.add(summary); top.add(hidden, BorderLayout.EAST); add(top, BorderLayout.NORTH);
        table.setRowHeight(52); table.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        table.getColumnModel().getColumn(0).setPreferredWidth(500);
        table.getColumnModel().getColumn(1).setPreferredWidth(180);
        table.setDefaultRenderer(Object.class, new javax.swing.table.DefaultTableCellRenderer() {
            public Component getTableCellRendererComponent(JTable t, Object value, boolean selected, boolean focused, int row, int column) {
                JLabel label = (JLabel) super.getTableCellRendererComponent(t, value, selected, focused, row, column);
                boolean changed = !rows.getValueAt(row,3).equals(rows.getValueAt(row,4));
                label.setFont(new Font(Font.DIALOG, changed && column >= 3 ? Font.BOLD : Font.PLAIN, t.getFont().getSize()));
                label.setToolTipText(String.valueOf(value));
                if (column == 0) label.setText("<html>" + MatchText.escape(String.valueOf(value)) + "</html>");
                return label;
            }
        });
        table.getSelectionModel().addListSelectionListener(e -> {
            int row = table.getSelectedRow();
            if (!e.getValueIsAdjusting() && row >= 0 && ranking != null && row < ranking.relevance.size()) {
                LiveRanking.Row result = ranking.relevance.get(row);
                filtered.setText(result.item.title + "\n" + result.item.channel + " | ID: " + result.item.id + "\n" + ranking.reasons.get(result.item.id));
                filtered.setCaretPosition(0);
            }
        });
        add(new JScrollPane(table));
        filtered.setEditable(false); filtered.setLineWrap(true); filtered.setWrapStyleWord(true); add(new JScrollPane(filtered), BorderLayout.SOUTH);
        hidden.setEnabled(false); hidden.addActionListener(e -> inspect());
    }
    private static DefaultTableModel model(String... columns) { return new DefaultTableModel(columns,0) {
        public boolean isCellEditable(int row, int column) { return false; }
    }; }
    public void reset() { restored.clear(); }
    public void update(List<YouTubeClient.Item> candidates, String query, String profile, Predicate<String> watched, boolean hide) {
        this.candidates = new ArrayList<>(candidates); this.query = query; this.watched = watched; this.hide = hide; recompute();
    }
    private void recompute() {
        ranking = new LiveRanking(candidates, query, watched, hide, restored);
        table.clearSelection(); rows.setRowCount(0);
        HashMap<String,Integer> freshRanks = new HashMap<>();
        for (int i=0;i<ranking.fresh.size();i++) freshRanks.put(ranking.fresh.get(i).item.id,i+1);
        boolean unchanged = ranking.fresh.size() == ranking.relevance.size();
        for (int i=0;i<ranking.relevance.size();i++) {
            LiveRanking.Row row=ranking.relevance.get(i); Integer rank=freshRanks.get(row.item.id);
            if(rank==null || rank != i+1) unchanged=false;
            rows.addRow(new Object[]{row.item.title,row.item.channel,row.score,i+1,rank==null ? "Filtered" : rank});
        }
        summary.setText("<html>Distinct channels in top 10: relevance " + LiveRanking.channelsTop10(ranking.relevance)
                + " | FreshFeed " + LiveRanking.channelsTop10(ranking.fresh)
                + "<br>Loaded results only (" + ranking.relevance.size() + " videos)."
                + (unchanged && !ranking.relevance.isEmpty() ? " No rank changes." : "") + "</html>");
        filtered.setText("Select a row to inspect its full title and ranking or filtering reason. Changed ranks are bold.");
        hidden.setEnabled(!ranking.reposts.isEmpty());
    }
    private void inspect() {
        JDialog dialog = new JDialog((Frame) SwingUtilities.getWindowAncestor(this), "Possible reposts", true);
        JPanel rows = new JPanel(); rows.setLayout(new BoxLayout(rows, BoxLayout.Y_AXIS));
        for (LiveRanking.Repost repost : ranking.reposts) {
            JPanel pair = new JPanel(new BorderLayout(8,8)); pair.setBorder(BorderFactory.createEmptyBorder(12,12,12,12));
            JTextArea text = new JTextArea("Kept: " + repost.winner.item.title + "\nChannel: " + repost.winner.item.channel + " | ID: " + repost.winner.item.id + " | Score: " + repost.winner.score
                    + "\n\nHidden: " + repost.hidden.item.title + "\nChannel: " + repost.hidden.item.channel + " | ID: " + repost.hidden.item.id + " | Score: " + repost.hidden.score + "\n\n" + repost.reason);
            text.setEditable(false); text.setLineWrap(true); text.setWrapStyleWord(true); text.setRows(9); pair.add(new JScrollPane(text));
            JButton restore = new JButton("Restore hidden candidate"); restore.addActionListener(e -> { restored.add(repost.hidden.item.id); recompute(); dialog.dispose(); });
            pair.add(restore, BorderLayout.SOUTH); rows.add(pair);
        }
        dialog.add(new JScrollPane(rows)); dialog.setSize(760,500); dialog.setLocationRelativeTo(this); dialog.setVisible(true);
    }
}
