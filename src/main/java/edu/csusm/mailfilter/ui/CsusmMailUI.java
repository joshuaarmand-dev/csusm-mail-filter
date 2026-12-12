package edu.csusm.mailfilter.ui;

import edu.csusm.mailfilter.model.Analysis;
import edu.csusm.mailfilter.model.Category;
import edu.csusm.mailfilter.model.Msg;
import edu.csusm.mailfilter.service.EmailAnalyzer;
import edu.csusm.mailfilter.service.GmailService;
import edu.csusm.mailfilter.service.LinkScanner;
import edu.csusm.mailfilter.store.CompaniesStore;
import edu.csusm.mailfilter.util.CsvExporter;
import edu.csusm.mailfilter.util.EmailUtils;

import com.google.api.services.gmail.model.Message;

import javax.swing.AbstractAction;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.DefaultListModel;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JEditorPane;
import javax.swing.JFileChooser;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JMenuItem;
import javax.swing.JPopupMenu;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JProgressBar;
import javax.swing.JScrollPane;
import javax.swing.JSpinner;
import javax.swing.JSplitPane;
import javax.swing.JTextField;
import javax.swing.KeyStroke;
import javax.swing.ListSelectionModel;
import javax.swing.SpinnerNumberModel;
import javax.swing.SwingConstants;
import javax.swing.SwingUtilities;
import javax.swing.SwingWorker;
import javax.swing.WindowConstants;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;

import java.awt.BorderLayout;
import java.awt.CardLayout;
import java.awt.Color;
import java.awt.Cursor;
import java.awt.Desktop;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.Toolkit;
import java.awt.event.ActionEvent;
import java.awt.event.KeyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;

import java.io.File;
import java.io.IOException;

import java.net.URI;

import java.nio.file.Files;
import java.nio.file.Path;

import java.time.LocalDate;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutionException;

/**
 * The main window. Three main tabs (Safe, Unfiltered, Unsafe) with sub-tabs
 * under Safe and Unsafe, a message list, and a details panel that explains
 * the verdict for the selected message.
 */
public class CsusmMailUI extends JFrame {

    private static final Path STORE_PATH =
            Path.of(System.getProperty("user.home"), ".csusm-filter", "companies.json");

    /** Sub-tabs for each main tab, in display order. Unfiltered has none. */
    static final List<Category> SAFE_SUBTABS =
            List.of(Category.SAFE_GENERAL, Category.SAFE_CANVAS, Category.SAFE_TEAMS);
    static final List<Category> UNSAFE_SUBTABS = List.of(Category.UNSAFE, Category.SPAM);

    private final GmailService gmailService = new GmailService();
    private final EmailAnalyzer emailAnalyzer = new EmailAnalyzer(new LinkScanner());
    private CompaniesStore store;

    /** Result of the most recent scan. */
    private Analysis lastAnalysis;

    /**
     * Messages from the most recent scan. After an allow/block change they are
     * re-checked straight away, without downloading anything again.
     */
    private List<Message> lastMessages = List.of();

    /** True once the user said "Sign in" in the dialog, until that sign-in succeeds or fails. */
    private boolean signInApproved;

    // Header
    private final JPanel header = new JPanel(new BorderLayout());
    private final JLabel title = new JLabel("CSUSM Mail Filter");
    private final JLabel scanLabel = new JLabel("Scan latest");
    private final JSpinner spTop = new JSpinner(new SpinnerNumberModel(100, 25, 1000, 25));
    private final JButton btnScan = new JButton("Scan inbox");
    private final JButton btnExport = new JButton("Export CSV");
    private final JButton btnTheme = new JButton("Dark mode");
    private final JButton btnAccount = new JButton("Sign in");
    private final JTextField search = new HintTextField("Search sender, subject or reason", 20);

    // Tabs
    private final JPanel tabBar = new JPanel();
    private final TabStrip mainTabs = new TabStrip(TabStrip.Size.MAIN);
    private final TabStrip subTabs = new TabStrip(TabStrip.Size.SUB);

    // Message list
    private final DefaultListModel<Msg> listModel = new DefaultListModel<>();
    private final JList<Msg> list = new JList<>(listModel);
    private final JPanel listCards = new JPanel(new CardLayout());
    private final JLabel emptyState = new JLabel("", SwingConstants.CENTER);
    private final JScrollPane listScroll = new JScrollPane(list);

    // Details
    private final JEditorPane details = new JEditorPane();
    private final JScrollPane detailsScroll = new JScrollPane(details);
    private final JPanel detailsActions = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 10));
    private final JButton btnOpen = new JButton("Open in Gmail");
    private final JButton btnAllow = new JButton("Allow domain");
    private final JButton btnBlock = new JButton("Block domain");
    private final JButton btnForget = new JButton("Remove from lists");

    // Status bar
    private final JPanel statusBar = new JPanel(new BorderLayout(12, 0));
    private final JLabel status = new JLabel("Ready");
    private final JProgressBar progress = new JProgressBar();

    private JSplitPane split;

    public static void main(String[] args) {
        System.setProperty("apple.awt.application.appearance", "system");
        System.setProperty("awt.useSystemAAFontSettings", "on");

        SwingUtilities.invokeLater(() -> {
            Theme.install(Theme.LIGHT);
            new CsusmMailUI().setVisible(true);
        });
    }

    public CsusmMailUI() {
        super("CSUSM Mail Filter");

        // Closing goes through closeApp() so an unsaved sign-in can be cancelled first.
        setDefaultCloseOperation(WindowConstants.DO_NOTHING_ON_CLOSE);
        addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosing(WindowEvent e) {
                closeApp();
            }
        });
        setSize(1240, 780);
        setMinimumSize(new Dimension(900, 560));
        setLocationRelativeTo(null);

        try {
            store = CompaniesStore.loadOrCreate(STORE_PATH);
        } catch (IOException e) {
            store = new CompaniesStore();
        }

        buildHeader();
        buildTabs();
        buildList();
        buildDetails();
        buildStatusBar();

        split = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT, listCards, detailsPanel());
        split.setResizeWeight(0.45);
        split.setDividerSize(1);
        split.setBorder(null);
        split.setContinuousLayout(true);

        JPanel center = new JPanel(new BorderLayout());
        center.add(tabBar, BorderLayout.NORTH);
        center.add(split, BorderLayout.CENTER);

        getContentPane().setLayout(new BorderLayout());
        getContentPane().add(header, BorderLayout.NORTH);
        getContentPane().add(center, BorderLayout.CENTER);
        getContentPane().add(statusBar, BorderLayout.SOUTH);

        installShortcuts();
        applyColors();
        refreshTabs();
        showSelection();

        SwingUtilities.invokeLater(() -> {
            split.setDividerLocation(0.46);
            startUp();
        });
    }

    // ---- Building the window -----------------------------------------------

    private void buildHeader() {
        title.setFont(Theme.font(17f, Font.BOLD));
        title.setBorder(BorderFactory.createEmptyBorder(0, 4, 0, 0));

        scanLabel.setFont(Theme.font(12f, Font.PLAIN));
        spTop.setToolTipText("How many of your newest inbox messages to scan");
        ((JSpinner.DefaultEditor) spTop.getEditor()).getTextField().setColumns(4);

        search.setToolTipText("Search sender, subject or reason (Ctrl/Cmd+F)");
        search.getDocument().addDocumentListener(new DocumentListener() {
            @Override
            public void insertUpdate(DocumentEvent e) {
                showSelection();
            }

            @Override
            public void removeUpdate(DocumentEvent e) {
                showSelection();
            }

            @Override
            public void changedUpdate(DocumentEvent e) {
                showSelection();
            }
        });

        btnScan.setFont(Theme.font(13f, Font.BOLD));
        btnScan.addActionListener(this::doScan);
        btnExport.addActionListener(e -> exportCsv());
        btnTheme.addActionListener(e -> toggleTheme());
        btnAccount.addActionListener(e -> showAccountMenu());
        btnAccount.setToolTipText("Sign in, sign out, or stop keeping you signed in on this computer");

        JPanel left = new JPanel(new FlowLayout(FlowLayout.LEFT, 10, 0));
        left.setOpaque(false);
        left.add(title);

        JPanel right = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        right.setOpaque(false);
        right.add(search);
        right.add(Box.createHorizontalStrut(8));
        right.add(scanLabel);
        right.add(spTop);
        right.add(btnScan);
        right.add(btnExport);
        right.add(btnTheme);
        right.add(btnAccount);

        header.setBorder(BorderFactory.createEmptyBorder(12, 14, 12, 14));
        header.add(left, BorderLayout.WEST);
        header.add(right, BorderLayout.EAST);
    }

    private void buildTabs() {
        mainTabs.setTabs(List.of(
                new TabStrip.Tab(Category.Group.SAFE.label, () -> Theme.current().safe),
                new TabStrip.Tab(Category.Group.UNFILTERED.label, () -> Theme.current().unfiltered),
                new TabStrip.Tab(Category.Group.UNSAFE.label, () -> Theme.current().unsafe)));
        mainTabs.onSelect(i -> {
            refreshSubTabs(true);
            showSelection();
        });
        subTabs.onSelect(i -> showSelection());

        JPanel mainRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
        mainRow.setOpaque(false);
        mainRow.add(mainTabs);

        JPanel subRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
        subRow.setOpaque(false);
        subRow.add(subTabs);

        tabBar.setLayout(new BoxLayout(tabBar, BoxLayout.Y_AXIS));
        tabBar.setBorder(BorderFactory.createEmptyBorder(12, 14, 6, 14));
        mainRow.setAlignmentX(LEFT_ALIGNMENT);
        subRow.setAlignmentX(LEFT_ALIGNMENT);
        tabBar.add(mainRow);
        tabBar.add(Box.createVerticalStrut(6));
        tabBar.add(subRow);
    }

    private void buildList() {
        list.setCellRenderer(new MessageRowRenderer());
        list.setFixedCellHeight(MessageRowRenderer.ROW_HEIGHT);
        list.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        list.addListSelectionListener(e -> {
            if (!e.getValueIsAdjusting()) {
                updateDetails();
            }
        });
        list.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent e) {
                if (e.getClickCount() == 2 && list.getSelectedValue() != null) {
                    openSelected();
                }
            }
        });
        list.getInputMap().put(KeyStroke.getKeyStroke(KeyEvent.VK_ENTER, 0), "open");
        list.getActionMap().put("open", new AbstractAction() {
            @Override
            public void actionPerformed(ActionEvent e) {
                openSelected();
            }
        });

        listScroll.setBorder(null);
        emptyState.setFont(Theme.font(13f, Font.PLAIN));

        listCards.add(listScroll, "list");
        listCards.add(emptyState, "empty");
    }

    private void buildDetails() {
        details.setContentType("text/html");
        details.setEditable(false);
        details.putClientProperty(JEditorPane.HONOR_DISPLAY_PROPERTIES, true);
        details.setFont(Theme.base());
        detailsScroll.setBorder(null);

        btnOpen.setFont(Theme.font(13f, Font.BOLD));
        btnOpen.addActionListener(e -> openSelected());
        btnAllow.addActionListener(e -> allowSelectedDomain());
        btnBlock.addActionListener(e -> blockSelectedDomain());
        btnForget.addActionListener(e -> forgetSelectedDomain());

        btnAllow.setToolTipText("Trust this sender's domain. Verified mail from it will be filed under Safe.");
        btnBlock.setToolTipText("Always file mail from this sender's domain under Unsafe.");
        btnForget.setToolTipText("Remove this sender's domain from both the allow and block lists.");

        detailsActions.add(btnOpen);
        detailsActions.add(btnAllow);
        detailsActions.add(btnBlock);
        detailsActions.add(btnForget);
    }

    private JComponent detailsPanel() {
        JPanel panel = new JPanel(new BorderLayout());
        panel.add(detailsScroll, BorderLayout.CENTER);
        panel.add(detailsActions, BorderLayout.SOUTH);
        return panel;
    }

    private void buildStatusBar() {
        status.setFont(Theme.font(12f, Font.PLAIN));
        progress.setPreferredSize(new Dimension(180, 6));
        progress.setVisible(false);
        progress.setBorderPainted(false);

        JPanel progressHolder = new JPanel(new FlowLayout(FlowLayout.RIGHT, 0, 4));
        progressHolder.setOpaque(false);
        progressHolder.add(progress);

        statusBar.setBorder(BorderFactory.createEmptyBorder(6, 16, 6, 16));
        statusBar.add(status, BorderLayout.CENTER);
        statusBar.add(progressHolder, BorderLayout.EAST);
    }

    private void installShortcuts() {
        int menuKey = Toolkit.getDefaultToolkit().getMenuShortcutKeyMaskEx();
        JComponent root = getRootPane();

        root.getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW)
                .put(KeyStroke.getKeyStroke(KeyEvent.VK_F, menuKey), "search");
        root.getActionMap().put("search", new AbstractAction() {
            @Override
            public void actionPerformed(ActionEvent e) {
                search.requestFocusInWindow();
                search.selectAll();
            }
        });

        root.getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW)
                .put(KeyStroke.getKeyStroke(KeyEvent.VK_R, menuKey), "scan");
        root.getActionMap().put("scan", new AbstractAction() {
            @Override
            public void actionPerformed(ActionEvent e) {
                if (btnScan.isEnabled()) {
                    btnScan.doClick();
                }
            }
        });
    }

    /** Re-applies theme colors to the parts that don't come from the look and feel. */
    private void applyColors() {
        Theme t = Theme.current();

        header.setBackground(t.brand);
        title.setForeground(Color.WHITE);
        scanLabel.setForeground(new Color(255, 255, 255, 200));

        tabBar.setBackground(t.background);
        list.setBackground(t.surface);
        listScroll.getViewport().setBackground(t.surface);
        emptyState.setOpaque(true);
        emptyState.setBackground(t.surface);
        emptyState.setForeground(t.mutedText);

        details.setBackground(t.surface);
        detailsScroll.getViewport().setBackground(t.surface);
        detailsActions.setBackground(t.surface);
        detailsActions.setBorder(BorderFactory.createMatteBorder(1, 0, 0, 0, t.line));

        statusBar.setBackground(t.background);
        statusBar.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(1, 0, 0, 0, t.line),
                BorderFactory.createEmptyBorder(6, 16, 6, 16)));
        status.setForeground(t.mutedText);

        // Switching look and feel resets borders, so set them again every time.
        listScroll.setBorder(null);
        detailsScroll.setBorder(null);
        listCards.setBorder(BorderFactory.createMatteBorder(1, 0, 0, 1, t.line));
        detailsScroll.setBorder(BorderFactory.createMatteBorder(1, 0, 0, 0, t.line));
        if (split != null) {
            split.setBorder(null);
            split.setBackground(t.line);
        }

        btnTheme.setText(t.dark ? "Light mode" : "Dark mode");
        updateDetails();
        repaint();
    }

    private void toggleTheme() {
        Theme.switchTo(Theme.current().dark ? Theme.LIGHT : Theme.DARK);
        applyColors();
    }

    // ---- What's shown ------------------------------------------------------

    private Category.Group selectedGroup() {
        return Category.Group.values()[mainTabs.selected()];
    }

    private List<Category> subTabsFor(Category.Group group) {
        return switch (group) {
            case SAFE -> SAFE_SUBTABS;
            case UNSAFE -> UNSAFE_SUBTABS;
            case UNFILTERED -> List.of();
        };
    }

    /** The category the list shows, or null for Unfiltered (which has no sub-tabs). */
    private Category selectedCategory() {
        List<Category> subs = subTabsFor(selectedGroup());
        return subs.isEmpty() ? Category.UNFILTERED : subs.get(Math.min(subTabs.selected(), subs.size() - 1));
    }

    private void refreshTabs() {
        Category.Group[] groups = Category.Group.values();

        for (int i = 0; i < groups.length; i++) {
            mainTabs.setCount(i, lastAnalysis == null ? 0 : lastAnalysis.inGroup(groups[i]).size());
        }

        refreshSubTabs(false);
    }

    private void refreshSubTabs(boolean groupChanged) {
        List<Category> subs = subTabsFor(selectedGroup());
        int keep = groupChanged ? 0 : subTabs.selected();
        List<TabStrip.Tab> tabs = new ArrayList<>();

        for (Category category : subs) {
            TabStrip.Tab tab = new TabStrip.Tab(category.label, () -> Theme.current().colorOf(category));
            tab.count = lastAnalysis == null ? 0 : lastAnalysis.get(category).size();
            tabs.add(tab);
        }

        subTabs.setTabs(tabs);

        if (!subs.isEmpty()) {
            subTabs.select(Math.min(keep, subs.size() - 1));
        }

        subTabs.setVisible(!subs.isEmpty());
        tabBar.revalidate();
    }

    /** Fills the list for the selected tab and search text, newest first. */
    private void showSelection() {
        Category category = selectedCategory();
        String query = search.getText().strip().toLowerCase(Locale.ROOT);
        String keepId = list.getSelectedValue() == null ? null : list.getSelectedValue().id;

        List<Msg> messages = new ArrayList<>(lastAnalysis == null ? List.of() : lastAnalysis.get(category));
        messages.removeIf(m -> !query.isEmpty() && !matches(m, query));
        messages.sort(Comparator.comparingLong((Msg m) -> m.receivedMillis).reversed());

        listModel.clear();
        messages.forEach(listModel::addElement);

        CardLayout cards = (CardLayout) listCards.getLayout();

        if (messages.isEmpty()) {
            emptyState.setText(emptyMessage(category, query));
            cards.show(listCards, "empty");
        } else {
            cards.show(listCards, "list");
            int index = 0;

            for (int i = 0; keepId != null && i < messages.size(); i++) {
                if (messages.get(i).id.equals(keepId)) {
                    index = i;
                }
            }

            list.setSelectedIndex(index);
            list.ensureIndexIsVisible(index);
        }

        updateDetails();
    }

    static boolean matches(Msg msg, String query) {
        String haystack = String.join(" ", msg.senderLabel(), msg.from, msg.subject, msg.snippet,
                String.join(" ", msg.reasons)).toLowerCase(Locale.ROOT);
        return haystack.contains(query);
    }

    private String emptyMessage(Category category, String query) {
        if (lastAnalysis == null) {
            return gmailService.isSignedIn() || gmailService.isRemembered()
                    ? "Scan your inbox to sort it into Safe, Unfiltered and Unsafe."
                    : "Sign in to Gmail to scan your inbox.";
        }

        if (!query.isEmpty()) {
            return "No messages here match “" + query + "”.";
        }

        return switch (category) {
            case SAFE_GENERAL -> "No verified mail from CSUSM or your allowed domains in this scan.";
            case SAFE_CANVAS -> "No Canvas notifications in this scan.";
            case SAFE_TEAMS -> "No Teams notifications in this scan.";
            case UNFILTERED -> "Nothing unfiltered. Every message matched a list or a rule.";
            case SPAM -> "No promotions or bulk mail in this scan.";
            case UNSAFE -> "No unsafe messages in this scan.";
        };
    }

    private void updateDetails() {
        Msg msg = list.getSelectedValue();
        details.setText(MessageDetails.describeHtml(msg, Theme.current()));
        details.setCaretPosition(0);

        boolean hasSelection = msg != null;
        btnOpen.setEnabled(hasSelection && btnScan.isEnabled());
        btnAllow.setEnabled(hasSelection && btnScan.isEnabled());
        btnBlock.setEnabled(hasSelection && btnScan.isEnabled());
        btnForget.setEnabled(hasSelection && btnScan.isEnabled());
    }

    private void showAnalysis(Analysis analysis) {
        lastAnalysis = analysis;
        refreshTabs();
        showSelection();
    }

    // ---- Scanning ----------------------------------------------------------

    private void doScan(ActionEvent ev) {
        if (!ensureSignInChoice(null)) {
            return;
        }

        int top = (Integer) spTop.getValue();

        setBusy(true);
        status("Signing in to Gmail…");
        progress.setIndeterminate(true);

        new SwingWorker<ScanOutcome, Void>() {
            @Override
            protected ScanOutcome doInBackground() throws Exception {
                long started = System.nanoTime();

                GmailService.FetchResult fetched = gmailService.fetchRecentInbox(top, (done, total) ->
                        SwingUtilities.invokeLater(() -> {
                            progress.setIndeterminate(false);
                            progress.setMaximum(Math.max(1, total));
                            progress.setValue(done);
                            status("Downloading " + done + " of " + total + " messages…");
                        }));

                SwingUtilities.invokeLater(() -> {
                    progress.setIndeterminate(true);
                    status("Checking senders, links and attachments…");
                });

                Analysis analysis = emailAnalyzer.analyzeMessages(fetched.messages(), store);
                double seconds = (System.nanoTime() - started) / 1e9;

                return new ScanOutcome(fetched, analysis, seconds);
            }

            @Override
            protected void done() {
                try {
                    ScanOutcome outcome = get();
                    lastMessages = outcome.fetched().messages();
                    updateAccountButton();
                    showAnalysis(outcome.analysis());

                    String summary = String.format("Scanned %d messages in %.1f s. Safe %d, Unfiltered %d, Unsafe %d.",
                            outcome.analysis().total(), outcome.seconds(),
                            outcome.analysis().safe().size(),
                            outcome.analysis().unfiltered().size(),
                            outcome.analysis().unsafe().size());

                    int failed = outcome.fetched().failedIds().size();

                    if (failed > 0) {
                        summary += " " + failed + " couldn't be downloaded because Gmail was busy. Scan again to retry them.";
                    }

                    status(summary);
                } catch (ExecutionException ex) {
                    // get() wraps whatever doInBackground threw; show the real error.
                    Throwable cause = (ex.getCause() != null) ? ex.getCause() : ex;
                    cause.printStackTrace();
                    status("Scan failed.");
                    error("Scan failed: " + describe(cause));
                } catch (InterruptedException ex) {
                    Thread.currentThread().interrupt();
                    status("Scan was interrupted.");
                } finally {
                    // Signed in now, or the sign-in failed: either way, ask again next time if needed.
                    signInApproved = false;
                    setBusy(false);
                    updateAccountButton();
                }
            }
        }.execute();
    }

    private record ScanOutcome(GmailService.FetchResult fetched, Analysis analysis, double seconds) {
    }

    /**
     * Re-checks the last scan's messages against the updated allow/block lists.
     * Nothing is downloaded, so this takes well under a second.
     */
    private void recheckWithUpdatedLists(String change) {
        if (lastMessages.isEmpty()) {
            status(change + ".");
            return;
        }

        List<Message> messages = lastMessages;

        new SwingWorker<Analysis, Void>() {
            @Override
            protected Analysis doInBackground() {
                return emailAnalyzer.analyzeMessages(messages, store);
            }

            @Override
            protected void done() {
                try {
                    Analysis analysis = get();
                    showAnalysis(analysis);
                    status(String.format("%s. Re-checked %d messages: Safe %d, Unfiltered %d, Unsafe %d.",
                            change, messages.size(), analysis.safe().size(),
                            analysis.unfiltered().size(), analysis.unsafe().size()));
                } catch (ExecutionException ex) {
                    Throwable cause = (ex.getCause() != null) ? ex.getCause() : ex;
                    error("Re-check failed: " + describe(cause));
                } catch (InterruptedException ex) {
                    Thread.currentThread().interrupt();
                }
            }
        }.execute();
    }

    private static String describe(Throwable error) {
        String message = error.getMessage();

        return (message == null || message.isBlank())
                ? error.getClass().getSimpleName()
                : message;
    }

    // ---- Signing in and out --------------------------------------------------

    /**
     * Runs once at launch. A session saved by an older version (which never
     * asked) is deleted. Then the app scans straight away only if the user
     * chose "Keep me signed in"; otherwise it asks them to sign in.
     */
    private void startUp() {
        boolean removedOldSession = GmailService.removeLegacySignIn();
        updateAccountButton();

        if (gmailService.hasSavedSignIn()) {
            btnScan.doClick();
            return;
        }

        String reason = removedOldSession
                ? "This version no longer keeps you signed in unless you ask, so your old saved sign-in was removed."
                : null;

        if (ensureSignInChoice(reason)) {
            btnScan.doClick();
        } else {
            showSelection();
        }
    }

    /**
     * Makes sure the user has chosen to sign in, asking with the sign-in
     * dialog if needed. Returns false if they chose "Not now".
     */
    private boolean ensureSignInChoice(String reason) {
        if (gmailService.isSignedIn() || gmailService.isRemembered() || signInApproved) {
            return true;
        }

        SignInDialog.Choice choice = SignInDialog.ask(this, reason);

        if (choice == SignInDialog.Choice.CANCEL) {
            status("Not signed in. Click Sign in or Scan inbox when you're ready.");
            return false;
        }

        gmailService.setRememberMe(choice == SignInDialog.Choice.SIGN_IN_AND_REMEMBER);
        signInApproved = true;
        status("Finish signing in on Google's page in your browser\u2026");
        return true;
    }

    private void updateAccountButton() {
        String email = gmailService.accountEmail();

        if (gmailService.isSignedIn()) {
            btnAccount.setText(email == null ? "Account" : email);
        } else {
            btnAccount.setText("Sign in");
        }
    }

    private void showAccountMenu() {
        if (!gmailService.isSignedIn()) {
            if (btnScan.isEnabled()) {
                btnScan.doClick();
            }

            return;
        }

        JPopupMenu menu = new JPopupMenu();
        String email = gmailService.accountEmail();

        JMenuItem who = new JMenuItem("Signed in as " + (email == null ? "your Google account" : email));
        who.setEnabled(false);
        menu.add(who);

        JMenuItem remembered = new JMenuItem(gmailService.isRemembered()
                ? "Kept signed in on this computer"
                : "You'll be signed out when you close the app");
        remembered.setEnabled(false);
        menu.add(remembered);
        menu.addSeparator();

        if (gmailService.isRemembered()) {
            JMenuItem forget = new JMenuItem("Forget me on this computer");
            forget.setToolTipText("Deletes the saved sign-in. You'll sign in again each time you open the app.");
            forget.addActionListener(e -> signOut(true));
            menu.add(forget);
        }

        JMenuItem signOut = new JMenuItem("Sign out");
        signOut.addActionListener(e -> signOut(false));
        menu.add(signOut);

        menu.show(btnAccount, 0, btnAccount.getHeight());
    }

    /**
     * Signs out: cancels the session with Google, deletes any saved sign-in,
     * and clears the downloaded mail from the window.
     *
     * @param signBackIn true for "Forget me on this computer": after forgetting,
     *                   offer to sign in again without remembering
     */
    private void signOut(boolean signBackIn) {
        setBusy(true);
        status("Signing out\u2026");

        new SwingWorker<Void, Void>() {
            @Override
            protected Void doInBackground() {
                gmailService.signOut();
                return null;
            }

            @Override
            protected void done() {
                setBusy(false);
                lastMessages = List.of();
                showAnalysis(null);
                updateAccountButton();
                status(signBackIn
                        ? "This computer no longer keeps you signed in."
                        : "Signed out. Your sign-in and downloaded mail were cleared from this computer.");

                if (signBackIn && ensureSignInChoice("This computer no longer keeps you signed in. "
                        + "Sign in again to keep scanning.")) {
                    btnScan.doClick();
                }
            }
        }.execute();
    }

    /**
     * Closes the window. A sign-in the user didn't ask to keep is cancelled
     * with Google first (waiting at most a few seconds if offline).
     */
    private void closeApp() {
        setVisible(false);

        Thread end = new Thread(gmailService::endSessionIfNotRemembered, "sign-out-on-close");
        end.setDaemon(true);
        end.start();

        try {
            end.join(5000);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }

        dispose();
        System.exit(0);
    }

    // ---- Actions -----------------------------------------------------------

    private String selectedDomain() {
        Msg msg = list.getSelectedValue();

        if (msg == null) {
            return null;
        }

        String domain = EmailUtils.senderDomain(msg.from);

        if (domain.isBlank()) {
            status("This message has no sender domain.");
            return null;
        }

        return domain;
    }

    private void allowSelectedDomain() {
        String domain = selectedDomain();

        if (domain == null) {
            return;
        }

        if (store.addAllowed(domain)) {
            saveStore();
        }

        recheckWithUpdatedLists("Allowed " + domain);
    }

    private void blockSelectedDomain() {
        String domain = selectedDomain();

        if (domain == null) {
            return;
        }

        if (store.addBlocked(domain)) {
            saveStore();
        }

        recheckWithUpdatedLists("Blocked " + domain);
    }

    private void forgetSelectedDomain() {
        String domain = selectedDomain();

        if (domain == null) {
            return;
        }

        boolean changed = store.removeAllowed(domain) | store.removeBlocked(domain);

        if (changed) {
            saveStore();
            recheckWithUpdatedLists("Removed " + domain + " from your lists");
        } else {
            status(domain + " isn't on your allow or block list.");
        }
    }

    private void openSelected() {
        Msg msg = list.getSelectedValue();

        if (msg == null) {
            return;
        }

        try {
            Desktop.getDesktop().browse(URI.create(msg.webLink));
        } catch (Exception ex) {
            error("Couldn't open Gmail: " + ex.getMessage());
        }
    }

    private void exportCsv() {
        if (lastAnalysis == null) {
            status("Run a scan first, then export.");
            return;
        }

        JFileChooser chooser = new JFileChooser();
        chooser.setSelectedFile(new File("csusm-mail-scan-" + LocalDate.now() + ".csv"));

        if (chooser.showSaveDialog(this) != JFileChooser.APPROVE_OPTION) {
            return;
        }

        Path path = chooser.getSelectedFile().toPath();

        if (!path.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".csv")) {
            path = path.resolveSibling(path.getFileName() + ".csv");
        }

        if (Files.exists(path)) {
            int answer = JOptionPane.showConfirmDialog(this,
                    path.getFileName() + " already exists. Replace it?",
                    "Export CSV", JOptionPane.YES_NO_OPTION);

            if (answer != JOptionPane.YES_OPTION) {
                return;
            }
        }

        try {
            CsvExporter.write(lastAnalysis, path);
            status("Exported " + path);
        } catch (IOException ex) {
            error("Export failed: " + ex.getMessage());
        }
    }

    private void saveStore() {
        try {
            store.save(STORE_PATH);
        } catch (IOException e) {
            error("Couldn't save your allow and block lists: " + e.getMessage());
        }
    }

    private void setBusy(boolean busy) {
        btnScan.setEnabled(!busy);
        btnExport.setEnabled(!busy);
        btnAccount.setEnabled(!busy);
        spTop.setEnabled(!busy);
        progress.setVisible(busy);
        btnScan.setText(busy ? "Scanning…" : "Scan inbox");
        setCursor(Cursor.getPredefinedCursor(busy ? Cursor.WAIT_CURSOR : Cursor.DEFAULT_CURSOR));
        updateDetails();
    }

    private void status(String message) {
        status.setText(message);
    }

    private void error(String message) {
        JOptionPane.showMessageDialog(this, message, "CSUSM Mail Filter", JOptionPane.ERROR_MESSAGE);
    }
}
