package edu.csusm.mailfilter.ui;

import edu.csusm.mailfilter.model.Category;

import javax.swing.SwingUtilities;
import javax.swing.UIManager;

import java.awt.Color;
import java.awt.Font;
import java.awt.Window;

/**
 * The app's colors and fonts, in a light and a dark version. Custom-painted
 * parts read from {@link #current()} every time they paint, so switching
 * themes only needs a repaint.
 */
public final class Theme {

    public static final Theme LIGHT = new Theme(false,
            new Color(0xFFFFFF), new Color(0xF3F5F8), new Color(0xE1E5EB),
            new Color(0x1C2430), new Color(0x5B6472), new Color(0x0B3B6F), new Color(0xE8EEF6),
            new Color(0x1F7A4D), new Color(0x3A5A80), new Color(0x9A5B00), new Color(0xB3261E));

    public static final Theme DARK = new Theme(true,
            new Color(0x1E242C), new Color(0x161B22), new Color(0x2C343E),
            new Color(0xE6EAF0), new Color(0x9AA4B2), new Color(0x0F2A4A), new Color(0x263445),
            new Color(0x4CC38A), new Color(0x8DB0D9), new Color(0xE0A23C), new Color(0xF2726A));

    private static Theme current = LIGHT;

    public final boolean dark;

    /** Main surfaces: the message list and details panel. */
    public final Color surface;

    /** Behind the surfaces: tab bar and status bar. */
    public final Color background;

    public final Color line;
    public final Color text;
    public final Color mutedText;

    /** The header bar. */
    public final Color brand;

    /** Selected row in the message list. */
    public final Color selection;

    public final Color safe;
    public final Color unfiltered;
    public final Color spam;
    public final Color unsafe;

    private Theme(boolean dark, Color surface, Color background, Color line, Color text, Color mutedText,
                  Color brand, Color selection, Color safe, Color unfiltered, Color spam, Color unsafe) {
        this.dark = dark;
        this.surface = surface;
        this.background = background;
        this.line = line;
        this.text = text;
        this.mutedText = mutedText;
        this.brand = brand;
        this.selection = selection;
        this.safe = safe;
        this.unfiltered = unfiltered;
        this.spam = spam;
        this.unsafe = unsafe;
    }

    public static Theme current() {
        return current;
    }

    /** The color that marks a category everywhere: tab, row stripe and verdict. */
    public Color colorOf(Category category) {
        return switch (category) {
            case SAFE_GENERAL, SAFE_CANVAS, SAFE_TEAMS -> safe;
            case UNFILTERED -> unfiltered;
            case SPAM -> spam;
            case UNSAFE -> unsafe;
        };
    }

    public Color colorOf(Category.Group group) {
        return switch (group) {
            case SAFE -> safe;
            case UNFILTERED -> unfiltered;
            case UNSAFE -> unsafe;
        };
    }

    /** A pale version of a color for backgrounds behind text. */
    public Color tint(Color color) {
        return blend(color, surface, dark ? 0.22 : 0.12);
    }

    public static Color blend(Color a, Color b, double amountOfA) {
        double t = Math.max(0, Math.min(1, amountOfA));
        return new Color(
                (int) Math.round(a.getRed() * t + b.getRed() * (1 - t)),
                (int) Math.round(a.getGreen() * t + b.getGreen() * (1 - t)),
                (int) Math.round(a.getBlue() * t + b.getBlue() * (1 - t)));
    }

    public static String hex(Color color) {
        return String.format("#%02x%02x%02x", color.getRed(), color.getGreen(), color.getBlue());
    }

    // ---- Fonts -------------------------------------------------------------

    public static Font base() {
        // Some looks (Metal) make the default label font bold, so set the style explicitly.
        Font font = UIManager.getFont("Label.font");
        return font != null ? font.deriveFont(Font.PLAIN, 13f) : new Font(Font.SANS_SERIF, Font.PLAIN, 13);
    }

    public static Font font(float size, int style) {
        return base().deriveFont(style, size);
    }

    // ---- Look and feel -----------------------------------------------------

    /**
     * Uses FlatLaf when it's on the classpath (it's in pom.xml), and the
     * system look otherwise. Loaded by name so the app still runs without it.
     */
    public static void install(Theme theme) {
        current = theme;

        String[] candidates = theme.dark
                ? new String[]{"com.formdev.flatlaf.themes.FlatMacDarkLaf", "com.formdev.flatlaf.FlatDarkLaf"}
                : new String[]{"com.formdev.flatlaf.themes.FlatMacLightLaf", "com.formdev.flatlaf.FlatLightLaf"};

        for (String className : candidates) {
            try {
                UIManager.setLookAndFeel(className);
                applyFlatLafTweaks(theme);
                return;
            } catch (Exception | LinkageError ignored) {
                // Not on the classpath; try the next one.
            }
        }

        try {
            UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName());
        } catch (Exception ignored) {
        }
    }

    /** Switches theme in place and repaints every open window. */
    public static void switchTo(Theme theme) {
        install(theme);

        for (Window window : Window.getWindows()) {
            SwingUtilities.updateComponentTreeUI(window);
            window.repaint();
        }
    }

    public static boolean usingFlatLaf() {
        return UIManager.getLookAndFeel() != null
                && UIManager.getLookAndFeel().getClass().getName().startsWith("com.formdev.flatlaf");
    }

    private static void applyFlatLafTweaks(Theme theme) {
        UIManager.put("Component.arc", 10);
        UIManager.put("Button.arc", 10);
        UIManager.put("TextComponent.arc", 10);
        UIManager.put("ScrollBar.showButtons", false);
        UIManager.put("ScrollBar.width", 10);
        UIManager.put("ScrollBar.thumbArc", 999);
        UIManager.put("ScrollBar.thumbInsets", new java.awt.Insets(2, 2, 2, 2));
        UIManager.put("Component.focusColor", theme.colorOf(Category.Group.UNFILTERED));
        UIManager.put("ProgressBar.arc", 999);
    }
}
