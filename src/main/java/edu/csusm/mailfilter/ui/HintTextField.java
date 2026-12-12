package edu.csusm.mailfilter.ui;

import javax.swing.JTextField;

import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Insets;
import java.awt.RenderingHints;

/**
 * A text field that shows a grey hint while it's empty. FlatLaf does this
 * itself through a client property; this covers the other looks and feels.
 */
public class HintTextField extends JTextField {

    private final String hint;

    public HintTextField(String hint, int columns) {
        super(columns);
        this.hint = hint;
        putClientProperty("JTextField.placeholderText", hint);
        putClientProperty("JTextField.showClearButton", true);
    }

    @Override
    protected void paintComponent(Graphics graphics) {
        super.paintComponent(graphics);

        if (!getText().isEmpty() || Theme.usingFlatLaf()) {
            return;
        }

        Graphics2D g = (Graphics2D) graphics.create();
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g.setColor(Theme.current().mutedText);
        g.setFont(getFont());
        Insets insets = getInsets();
        int baseline = insets.top + (getHeight() - insets.top - insets.bottom + g.getFontMetrics().getAscent()
                - g.getFontMetrics().getDescent()) / 2;
        g.drawString(hint, insets.left + 2, baseline);
        g.dispose();
    }
}
