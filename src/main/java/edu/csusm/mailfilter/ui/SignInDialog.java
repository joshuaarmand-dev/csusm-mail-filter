package edu.csusm.mailfilter.ui;

import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComponent;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.KeyStroke;

import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.Frame;
import java.awt.event.KeyEvent;

/**
 * Asks the user to sign in to Gmail, with an opt-in "Keep me signed in on
 * this computer" box. Unchecked by default: unless the user ticks it,
 * nothing about the sign-in is saved.
 */
public final class SignInDialog extends JDialog {

    /** What the user chose. */
    public enum Choice { SIGN_IN, SIGN_IN_AND_REMEMBER, CANCEL }

    private Choice choice = Choice.CANCEL;

    private SignInDialog(Frame owner, String reason) {
        super(owner, "Sign in to Gmail", true);

        Theme theme = Theme.current();

        JLabel heading = new JLabel("Sign in to Gmail");
        heading.setFont(Theme.font(17f, Font.BOLD));
        heading.setForeground(theme.text);

        JLabel body = new JLabel("<html><div style='width:330px'>"
                + (reason == null ? "" : reason + "<br><br>")
                + "CSUSM Mail Filter needs <b>read-only</b> access to your inbox. You'll finish signing in "
                + "on Google's page in your browser, and choose which account to use.</div></html>");
        body.setFont(Theme.font(13f, Font.PLAIN));
        body.setForeground(theme.text);

        JCheckBox remember = new JCheckBox("Keep me signed in on this computer");
        remember.setFont(Theme.font(13f, Font.PLAIN));
        remember.setForeground(theme.text);
        remember.setOpaque(false);
        remember.setSelected(false);

        JLabel note = new JLabel("<html><div style='width:330px'>Leave this off on shared or lab computers. "
                + "Without it, you're signed out when you close the app. You can turn it off later "
                + "from the account menu.</div></html>");
        note.setFont(Theme.font(12f, Font.PLAIN));
        note.setForeground(theme.mutedText);

        JButton signIn = new JButton("Sign in with Google");
        signIn.setFont(Theme.font(13f, Font.BOLD));
        signIn.addActionListener(e -> {
            choice = remember.isSelected() ? Choice.SIGN_IN_AND_REMEMBER : Choice.SIGN_IN;
            dispose();
        });

        JButton cancel = new JButton("Not now");
        cancel.addActionListener(e -> dispose());

        JPanel content = new JPanel();
        content.setLayout(new BoxLayout(content, BoxLayout.Y_AXIS));
        content.setBackground(theme.surface);
        content.setBorder(BorderFactory.createEmptyBorder(22, 24, 12, 24));

        for (JComponent c : new JComponent[]{heading, body, remember, note}) {
            c.setAlignmentX(Component.LEFT_ALIGNMENT);
        }

        content.add(heading);
        content.add(Box.createVerticalStrut(10));
        content.add(body);
        content.add(Box.createVerticalStrut(16));
        content.add(remember);
        content.add(Box.createVerticalStrut(4));
        content.add(note);

        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        buttons.setBackground(theme.surface);
        buttons.setBorder(BorderFactory.createEmptyBorder(8, 24, 18, 24));
        buttons.add(cancel);
        buttons.add(signIn);

        getContentPane().setLayout(new BorderLayout());
        getContentPane().setBackground(theme.surface);
        getContentPane().add(content, BorderLayout.CENTER);
        getContentPane().add(buttons, BorderLayout.SOUTH);

        getRootPane().setDefaultButton(signIn);
        getRootPane().registerKeyboardAction(e -> dispose(),
                KeyStroke.getKeyStroke(KeyEvent.VK_ESCAPE, 0), JComponent.WHEN_IN_FOCUSED_WINDOW);

        setResizable(false);
        pack();
        setLocationRelativeTo(owner);
    }

    /**
     * Shows the dialog and waits for an answer.
     *
     * @param reason optional first line, e.g. why the user is being asked again
     */
    public static Choice ask(Frame owner, String reason) {
        SignInDialog dialog = new SignInDialog(owner, reason);
        dialog.setVisible(true);
        return dialog.choice;
    }
}
