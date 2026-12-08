import javax.swing.*;
import java.awt.Point;
import java.lang.reflect.*;
import java.nio.file.*;

/** Optional desktop Swing regression; uses isolated in-memory preferences, never saved user data. */
public class NavigationChecks {
    private static Object field(Object target, String name) throws Exception {
        Field field=target.getClass().getDeclaredField(name); field.setAccessible(true); return field.get(target);
    }
    private static void call(Object target, String name, String page) throws Exception {
        Method method=target.getClass().getDeclaredMethod(name,String.class); method.setAccessible(true); method.invoke(target,page);
    }
    public static void main(String[] args) throws Exception {
        SearchEngine engine=new SearchEngine(RealVideos.load(Paths.get("catalogs/real-videos.json")));
        LocalStore.State preferences=new LocalStore.State(); preferences.includeWatched=true;
        Path temporary=Files.createTempDirectory("freshfeed-navigation-");
        Object[] app=new Object[1]; Throwable[] failure=new Throwable[1];
        try {
            SwingUtilities.invokeAndWait(() -> {
                try {
                    AppTheme.install(true);
                    Constructor<FreshFeedApp> constructor=FreshFeedApp.class.getDeclaredConstructor(SearchEngine.class,LocalStore.class,LocalStore.State.class);
                    constructor.setAccessible(true); app[0]=constructor.newInstance(engine,new LocalStore(temporary.resolve("test.properties")),preferences);
                    Method open=FreshFeedApp.class.getDeclaredMethod("open"); open.setAccessible(true); open.invoke(app[0]);
                    call(app[0],"openPage","Search");
                    ((JTextField)field(app[0],"query")).setText("elastic");
                    ((JTextField)field(app[0],"query")).postActionEvent();
                } catch(Throwable error) { failure[0]=error; }
            });
            SwingUtilities.invokeAndWait(() -> {
                try {
                    if(failure[0]!=null) return;
                    JList<?> results=(JList<?>)field(app[0],"results");
                    if(results.getModel().getSize()==0) throw new AssertionError("No elastic result");
                    results.setSelectedIndex(0);
                    JEditorPane transcript=(JEditorPane)field(app[0],"transcript");
                    JViewport viewport=(JViewport)transcript.getParent(); viewport.setViewPosition(new Point(0,40));
                    Point position=viewport.getViewPosition(); Object selected=results.getSelectedValue();
                    Object search=field(app[0],"lastSearch"); Object topic=((JComboBox<?>)field(app[0],"category")).getSelectedItem();
                    call(app[0],"openPage","Algorithm comparison"); call(app[0],"openPage","Search"); call(app[0],"openPage","Search");
                    if(field(app[0],"lastSearch")!=search || results.getSelectedValue()!=selected
                            || !((JTextField)field(app[0],"query")).getText().equals("elastic")
                            || ((JComboBox<?>)field(app[0],"searchMode")).getSelectedIndex()!=1
                            || !java.util.Objects.equals(topic,((JComboBox<?>)field(app[0],"category")).getSelectedItem())
                            || !preferences.includeWatched || !position.equals(viewport.getViewPosition())) throw new AssertionError("Navigation changed search state");
                    System.out.println("PASS: elastic Search -> comparison -> Search (twice) preserves query, mode, topic, Show watched, result identity, selection and transcript scroll; search not rerun.");
                } catch(Throwable error) { failure[0]=error; }
                finally { try { if(app[0]!=null) ((JFrame)field(app[0],"frame")).dispose(); } catch(Exception ignored) { } }
            });
        } finally {
            Files.deleteIfExists(temporary.resolve("test.properties")); Files.deleteIfExists(temporary);
        }
        if(failure[0]!=null) { failure[0].printStackTrace(); System.exit(1); }
        System.exit(0);
    }
}
