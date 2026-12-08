import javax.swing.*;
import javax.swing.event.*;
import java.awt.event.*;
import java.util.function.Consumer;

/** Local dropdown; its only search callback is explicit Enter or mouse selection. */
public class QuerySuggestions {
    private final JTextField field;
    private final Consumer<String> search;
    private final JPopupMenu popup = new JPopupMenu();
    private final DefaultListModel<String> model = new DefaultListModel<>();
    private final JList<String> list = new JList<>(model);
    private boolean active;
    public QuerySuggestions(JTextField field, Consumer<String> search) {
        this.field = field; this.search = search;
        popup.setFocusable(false); list.setFocusable(false); list.setFixedCellHeight(30);
        list.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        list.getAccessibleContext().setAccessibleName("Suggested YouTube queries");
        popup.add(new JScrollPane(list));
        field.getDocument().addDocumentListener(new DocumentListener() {
            public void insertUpdate(DocumentEvent e) { update(); }
            public void removeUpdate(DocumentEvent e) { update(); }
            public void changedUpdate(DocumentEvent e) { update(); }
        });
        bind("DOWN", "suggest-next", 1); bind("UP", "suggest-previous", -1);
        field.getInputMap().put(KeyStroke.getKeyStroke("ESCAPE"), "suggest-close");
        field.getActionMap().put("suggest-close", new AbstractAction() { public void actionPerformed(ActionEvent e) { hide(); } });
        field.addActionListener(e -> {
            String selected = active ? list.getSelectedValue() : null;
            hide(); search.accept(selected == null ? field.getText() : selected);
        });
        list.addMouseListener(new MouseAdapter() {
            public void mouseClicked(MouseEvent e) {
                int index = list.locationToIndex(e.getPoint());
                if (index >= 0 && list.getCellBounds(index, index).contains(e.getPoint())) {
                    String selected = model.get(index); hide(); search.accept(selected);
                }
            }
        });
        field.addFocusListener(new FocusAdapter() { public void focusLost(FocusEvent e) { hide(); } });
        popup.addPopupMenuListener(new PopupMenuListener() {
            public void popupMenuWillBecomeVisible(PopupMenuEvent e) { }
            public void popupMenuWillBecomeInvisible(PopupMenuEvent e) { active = false; }
            public void popupMenuCanceled(PopupMenuEvent e) { active = false; }
        });
    }
    private void update() {
        model.clear(); for (String value : FreshFeedTopics.suggest(field.getText())) model.addElement(value);
        list.clearSelection(); active = !model.isEmpty();
        if (!active) { hide(); return; }
        list.setVisibleRowCount(model.size());
        if (field.isShowing() && field.hasFocus()) {
            popup.setPopupSize(Math.max(280, field.getWidth()), model.size() * 30 + 8);
            popup.show(field, 0, field.getHeight());
        }
    }
    private void bind(String key, String action, int direction) {
        field.getInputMap().put(KeyStroke.getKeyStroke(key), action);
        field.getActionMap().put(action, new AbstractAction() {
            public void actionPerformed(ActionEvent e) {
                if (!active) update();
                if (model.isEmpty()) return;
                int current = list.getSelectedIndex();
                int next = current < 0 ? (direction > 0 ? 0 : model.size() - 1) : Math.floorMod(current + direction, model.size());
                list.setSelectedIndex(next); list.ensureIndexIsVisible(next);
            }
        });
    }
    public void hide() { active = false; popup.setVisible(false); }
}
