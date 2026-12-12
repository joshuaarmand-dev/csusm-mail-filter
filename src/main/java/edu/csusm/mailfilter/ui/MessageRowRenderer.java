package edu.csusm.mailfilter.ui;

import edu.csusm.mailfilter.model.Category;
import edu.csusm.mailfilter.model.Msg;

import javax.swing.JComponent;
import javax.swing.JList;
import javax.swing.ListCellRenderer;

import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;

/**
 * One row in the message list: a stripe in the category's color, the sender
 * and date on the first line, the subject on the second, and a preview of
 * the body on the third. Unsafe and spam rows show their top reason instead
 * of the preview, so the risk is visible without opening the message.
 */
public class MessageRowRenderer extends JComponent implements ListCellRenderer<Msg> {

    static final int ROW_HEIGHT = 74;

    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("h:mm a");
    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("MMM d");

    private Msg msg;
    private boolean selected;

    @Override
    public Component getListCellRendererComponent(JList<? extends Msg> list, Msg value, int index,
                                                  boolean isSelected, boolean cellHasFocus) {
        this.msg = value;
        this.selected = isSelected;
        return this;
    }

    @Override
    public Dimension getPreferredSize() {
        return new Dimension(320, ROW_HEIGHT);
    }

    @Override
    protected void paintComponent(Graphics graphics) {
        if (msg == null) {
            return;
        }

        Graphics2D g = (Graphics2D) graphics.create();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);

        Theme theme = Theme.current();
        Color color = theme.colorOf(msg.category);
        int w = getWidth();
        int h = getHeight();

        g.setColor(selected ? theme.selection : theme.surface);
        g.fillRect(0, 0, w, h);

        g.setColor(color);
        g.fillRoundRect(8, 10, 4, h - 20, 4, 4);

        g.setColor(theme.line);
        g.fillRect(20, h - 1, w - 20, 1);

        int left = 24;
        int right = w - 14;

        // Line 1: sender and date
        Font senderFont = Theme.font(13f, Font.BOLD);
        Font dateFont = Theme.font(12f, Font.PLAIN);
        String date = shortDate(msg.receivedMillis, msg.received);
        g.setFont(dateFont);
        FontMetrics dateMetrics = g.getFontMetrics();
        int dateWidth = dateMetrics.stringWidth(date);
        g.setColor(theme.mutedText);
        g.drawString(date, right - dateWidth, 24);

        g.setFont(senderFont);
        g.setColor(theme.text);
        g.drawString(fit(msg.senderLabel(), g.getFontMetrics(), right - dateWidth - left - 12), left, 24);

        // Line 2: subject
        g.setFont(Theme.font(13f, Font.PLAIN));
        g.setColor(theme.text);
        g.drawString(fit(msg.subject, g.getFontMetrics(), right - left), left, 44);

        // Line 3: top reason for risky mail, otherwise the preview
        boolean risky = msg.category.group == Category.Group.UNSAFE && !msg.reasons.isEmpty();
        String third = risky ? msg.reasons.get(0) : msg.snippet;
        g.setFont(Theme.font(12f, Font.PLAIN));
        g.setColor(risky ? color : theme.mutedText);
        g.drawString(fit(third == null ? "" : third, g.getFontMetrics(), right - left), left, 63);

        g.dispose();
    }

    /** "3:42 PM" for today, "Dec 9" otherwise. */
    static String shortDate(long millis, String fallback) {
        if (millis <= 0) {
            return fallback == null ? "" : fallback;
        }

        var dateTime = Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault());
        return dateTime.toLocalDate().equals(LocalDate.now()) ? TIME.format(dateTime) : DAY.format(dateTime);
    }

    /** Cuts text to fit the width, ending with an ellipsis. */
    static String fit(String text, FontMetrics metrics, int width) {
        if (text == null) {
            return "";
        }

        if (metrics.stringWidth(text) <= width) {
            return text;
        }

        String ellipsis = "…";
        int end = text.length();

        while (end > 0 && metrics.stringWidth(text.substring(0, end) + ellipsis) > width) {
            end--;
        }

        return text.substring(0, end).stripTrailing() + ellipsis;
    }
}
