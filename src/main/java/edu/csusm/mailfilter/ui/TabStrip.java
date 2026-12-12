package edu.csusm.mailfilter.ui;

import javax.swing.JComponent;

import java.awt.Color;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.event.FocusAdapter;
import java.awt.event.FocusEvent;
import java.awt.event.KeyAdapter;
import java.awt.event.KeyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.ArrayList;
import java.util.List;
import java.util.function.IntConsumer;
import java.util.function.Supplier;

/**
 * A row of tabs, each with a label, a count and a color. Used twice: large
 * for the three main tabs, small for the sub-tabs under Safe and Unsafe.
 *
 * <p>Painted by hand so it looks the same under any look and feel. Click a
 * tab, or focus the strip and use the arrow keys.</p>
 */
public class TabStrip extends JComponent {

    public enum Size { MAIN, SUB }

    /** One tab. The color is looked up at paint time so it follows the theme. */
    public static final class Tab {
        final String label;
        final Supplier<Color> color;
        int count;

        public Tab(String label, Supplier<Color> color) {
            this.label = label;
            this.color = color;
        }
    }

    private final Size size;
    private final List<Tab> tabs = new ArrayList<>();
    private final List<Rectangle> bounds = new ArrayList<>();
    private int selected;
    private int hovered = -1;
    private IntConsumer onSelect = i -> { };

    public TabStrip(Size size) {
        this.size = size;
        setFocusable(true);
        setOpaque(false);
        setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));

        MouseAdapter mouse = new MouseAdapter() {
            @Override
            public void mousePressed(MouseEvent e) {
                int index = indexAt(e.getX(), e.getY());

                if (index >= 0) {
                    requestFocusInWindow();
                    select(index);
                }
            }

            @Override
            public void mouseMoved(MouseEvent e) {
                int index = indexAt(e.getX(), e.getY());

                if (index != hovered) {
                    hovered = index;
                    repaint();
                }
            }

            @Override
            public void mouseExited(MouseEvent e) {
                hovered = -1;
                repaint();
            }
        };

        addMouseListener(mouse);
        addMouseMotionListener(mouse);

        addKeyListener(new KeyAdapter() {
            @Override
            public void keyPressed(KeyEvent e) {
                if (tabs.isEmpty()) {
                    return;
                }

                if (e.getKeyCode() == KeyEvent.VK_RIGHT) {
                    select((selected + 1) % tabs.size());
                } else if (e.getKeyCode() == KeyEvent.VK_LEFT) {
                    select((selected - 1 + tabs.size()) % tabs.size());
                }
            }
        });

        addFocusListener(new FocusAdapter() {
            @Override
            public void focusGained(FocusEvent e) {
                repaint();
            }

            @Override
            public void focusLost(FocusEvent e) {
                repaint();
            }
        });
    }

    public void setTabs(List<Tab> newTabs) {
        tabs.clear();
        tabs.addAll(newTabs);
        selected = Math.min(selected, Math.max(0, tabs.size() - 1));
        revalidate();
        repaint();
    }

    public void setCount(int index, int count) {
        tabs.get(index).count = count;
        revalidate();
        repaint();
    }

    public int selected() {
        return selected;
    }

    public void onSelect(IntConsumer listener) {
        this.onSelect = listener;
    }

    public void select(int index) {
        if (index < 0 || index >= tabs.size()) {
            return;
        }

        selected = index;
        repaint();
        onSelect.accept(index);
    }

    // ---- Layout and painting -----------------------------------------------

    private Font labelFont() {
        return size == Size.MAIN ? Theme.font(15f, Font.BOLD) : Theme.font(13f, Font.PLAIN);
    }

    private Font countFont() {
        return Theme.font(size == Size.MAIN ? 12f : 11f, Font.BOLD);
    }

    private int height() {
        return size == Size.MAIN ? 46 : 34;
    }

    private void layoutTabs(FontMetrics label, FontMetrics count) {
        bounds.clear();
        int x = 0;
        int padding = size == Size.MAIN ? 18 : 12;

        for (Tab tab : tabs) {
            int width = padding + label.stringWidth(tab.label) + 8 + countWidth(count, tab.count) + padding;
            bounds.add(new Rectangle(x, 0, width, height()));
            x += width + (size == Size.MAIN ? 8 : 4);
        }
    }

    private static int countWidth(FontMetrics metrics, int count) {
        return Math.max(22, metrics.stringWidth(String.valueOf(count)) + 12);
    }

    @Override
    public Dimension getPreferredSize() {
        FontMetrics label = getFontMetrics(labelFont());
        FontMetrics count = getFontMetrics(countFont());
        layoutTabs(label, count);
        int width = bounds.isEmpty() ? 0 : bounds.get(bounds.size() - 1).x + bounds.get(bounds.size() - 1).width;
        return new Dimension(width, height());
    }

    private int indexAt(int x, int y) {
        for (int i = 0; i < bounds.size(); i++) {
            if (bounds.get(i).contains(x, y)) {
                return i;
            }
        }

        return -1;
    }

    @Override
    protected void paintComponent(Graphics graphics) {
        Graphics2D g = (Graphics2D) graphics.create();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);

        Theme theme = Theme.current();
        Font labelFont = labelFont();
        Font countFont = countFont();
        FontMetrics label = g.getFontMetrics(labelFont);
        FontMetrics count = g.getFontMetrics(countFont);
        layoutTabs(label, count);

        for (int i = 0; i < tabs.size(); i++) {
            Tab tab = tabs.get(i);
            Rectangle r = bounds.get(i);
            Color color = tab.color.get();
            boolean isSelected = i == selected;
            boolean isHovered = i == hovered;

            if (size == Size.MAIN) {
                if (isSelected) {
                    g.setColor(theme.surface);
                    g.fillRoundRect(r.x, r.y + 2, r.width, r.height - 2, 12, 12);
                    g.setColor(theme.line);
                    g.drawRoundRect(r.x, r.y + 2, r.width - 1, r.height - 3, 12, 12);
                    g.setColor(color);
                    g.fillRoundRect(r.x + 10, r.y + r.height - 4, r.width - 20, 3, 3, 3);
                } else if (isHovered) {
                    g.setColor(Theme.blend(theme.surface, theme.background, 0.6));
                    g.fillRoundRect(r.x, r.y + 2, r.width, r.height - 2, 12, 12);
                }
            } else {
                if (isSelected) {
                    g.setColor(theme.tint(color));
                    g.fillRoundRect(r.x, r.y + 4, r.width, r.height - 8, r.height - 8, r.height - 8);
                } else if (isHovered) {
                    g.setColor(Theme.blend(theme.line, theme.background, 0.5));
                    g.fillRoundRect(r.x, r.y + 4, r.width, r.height - 8, r.height - 8, r.height - 8);
                }
            }

            int padding = size == Size.MAIN ? 18 : 12;
            int baseline = r.y + (r.height + label.getAscent() - label.getDescent()) / 2;

            g.setFont(labelFont);
            g.setColor(isSelected ? (size == Size.SUB ? color : theme.text) : theme.mutedText);
            g.drawString(tab.label, r.x + padding, baseline);

            // Count badge
            String countText = String.valueOf(tab.count);
            int badgeWidth = countWidth(count, tab.count);
            int badgeHeight = size == Size.MAIN ? 20 : 18;
            int badgeX = r.x + padding + label.stringWidth(tab.label) + 8;
            int badgeY = r.y + (r.height - badgeHeight) / 2;

            g.setColor(isSelected || tab.count > 0 ? (size == Size.MAIN && isSelected ? color : theme.tint(color))
                    : Theme.blend(theme.line, theme.background, 0.6));
            g.fillRoundRect(badgeX, badgeY, badgeWidth, badgeHeight, badgeHeight, badgeHeight);

            g.setFont(countFont);
            g.setColor(size == Size.MAIN && isSelected ? Color.WHITE : (tab.count > 0 ? color : theme.mutedText));
            g.drawString(countText, badgeX + (badgeWidth - count.stringWidth(countText)) / 2,
                    badgeY + (badgeHeight + count.getAscent() - count.getDescent()) / 2);

            if (isSelected && isFocusOwner()) {
                g.setColor(theme.colorOf(edu.csusm.mailfilter.model.Category.Group.UNFILTERED));
                g.drawRoundRect(r.x + 1, r.y + (size == Size.MAIN ? 3 : 5), r.width - 3,
                        r.height - (size == Size.MAIN ? 5 : 11), 12, 12);
            }
        }

        g.dispose();
    }
}
