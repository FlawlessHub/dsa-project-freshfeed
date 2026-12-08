import javax.swing.*;
import javax.swing.border.EmptyBorder;
import java.awt.*;
import java.util.function.Consumer;

/** Selecting a topic is local; only clicking a query invokes the existing search screen. */
public class BrowsePanel extends JPanel {
    public BrowsePanel(Consumer<String> search) {
        setLayout(new BorderLayout(16, 16)); setBorder(new EmptyBorder(24, 24, 24, 24));
        add(new JLabel("Browse FreshFeed topics - choose a suggestion to search YouTube."), BorderLayout.NORTH);
        JList<FreshFeedTopics.Topic> topics = new JList<>(FreshFeedTopics.ALL.toArray(new FreshFeedTopics.Topic[0]));
        topics.setSelectionMode(ListSelectionModel.SINGLE_SELECTION); topics.setFixedCellHeight(42);
        topics.getAccessibleContext().setAccessibleName("FreshFeed topics");
        JPanel choices = new JPanel(); choices.setLayout(new BoxLayout(choices, BoxLayout.Y_AXIS));
        topics.addListSelectionListener(e -> {
            if (e.getValueIsAdjusting() || topics.getSelectedValue() == null) return;
            choices.removeAll();
            JLabel heading = new JLabel(topics.getSelectedValue().name); heading.setFont(heading.getFont().deriveFont(Font.BOLD, 20f));
            choices.add(heading); choices.add(Box.createVerticalStrut(16));
            for (String query : topics.getSelectedValue().queries) {
                JButton button = new JButton(query); button.setMargin(new Insets(12, 16, 12, 16));
                button.addActionListener(event -> search.accept(query)); choices.add(button); choices.add(Box.createVerticalStrut(10));
            }
            choices.revalidate(); choices.repaint();
        });
        JSplitPane split = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT, new JScrollPane(topics), new JScrollPane(choices));
        split.setResizeWeight(.4); split.setDividerLocation(360); add(split); topics.setSelectedIndex(0);
    }
}
