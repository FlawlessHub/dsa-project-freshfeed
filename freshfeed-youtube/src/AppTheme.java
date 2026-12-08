import com.formdev.flatlaf.FlatDarkLaf;
import com.formdev.flatlaf.FlatLightLaf;
import com.formdev.flatlaf.FlatLaf;
import javax.swing.UIManager;
import javax.swing.plaf.FontUIResource;
import java.awt.Color;
import java.util.HashMap;

/** FlatLaf supplies focus, selection, and HiDPI behavior in both palettes. */
public class AppTheme {
    private static boolean dark;

    public static void install(boolean useDark) {
        dark = useDark;
        HashMap<String, String> defaults = new HashMap<>();
        defaults.put("@background", dark ? "#111C2E" : "#F3F6FA");
        defaults.put("@foreground", dark ? "#E5EDF7" : "#18283F");
        defaults.put("@accentColor", dark ? "#7AB8FF" : "#225FC7");
        defaults.put("TextComponent.arc", "10");
        defaults.put("Component.arc", "10");
        defaults.put("Button.arc", "10");
        defaults.put("Component.focusWidth", "2");
        defaults.put("Component.borderColor", dark ? "#34455E" : "#CCD6E4");
        defaults.put("List.selectionBackground", dark ? "#284D78" : "#DCEAFF");
        defaults.put("List.selectionForeground", dark ? "#FFFFFF" : "#142B4A");
        defaults.put("List.background", dark ? "#17243A" : "#FFFFFF");
        defaults.put("EditorPane.background", dark ? "#17243A" : "#FFFFFF");
        defaults.put("TextField.background", dark ? "#17243A" : "#FFFFFF");
        FlatLaf.setGlobalExtraDefaults(defaults);
        boolean installed = dark ? FlatDarkLaf.setup() : FlatLightLaf.setup();
        if (!installed) { throw new IllegalStateException("Could not install FlatLaf"); }
        UIManager.put("defaultFont", new FontUIResource("SansSerif", java.awt.Font.PLAIN, 14));
    }

    public static Color surface() { return color(dark ? "17243A" : "FFFFFF"); }
    public static Color muted() { return color(dark ? "ACBCD2" : "52647B"); }
    public static Color border() { return color(dark ? "34455E" : "CCD6E4"); }
    public static Color foreground() { return color(dark ? "E5EDF7" : "18283F"); }
    public static Color accent() { return color(dark ? "A5D0FF" : "225FC7"); }
    public static String highlightBackground() { return dark ? "#426188" : "#D5E7FF"; }
    public static String highlightForeground() { return dark ? "#FFFFFF" : "#102E55"; }
    public static String hex(Color color) { return String.format("#%02x%02x%02x", color.getRed(), color.getGreen(), color.getBlue()); }
    private static Color color(String hex) { return new Color(Integer.parseInt(hex, 16)); }
}
