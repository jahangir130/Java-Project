package com.morsestudio.ui;

import com.morsestudio.core.MorseAlphabet;
import com.morsestudio.core.MorseCodec;
import com.morsestudio.core.TranslationResult;
import com.morsestudio.data.LocalDatabase;
import com.morsestudio.history.TranslationHistory;
import com.morsestudio.model.Direction;
import com.morsestudio.model.TranslationRecord;
import com.morsestudio.model.UserAccount;
import com.morsestudio.model.UserRole;
import com.morsestudio.model.UserSettings;
import com.morsestudio.playback.MorsePlayer;
import com.morsestudio.playback.PlaybackSettings;
import javax.swing.*;
import javax.swing.border.EmptyBorder;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import javax.swing.table.DefaultTableModel;
import java.awt.*;
import java.awt.datatransfer.StringSelection;
import java.awt.event.ActionEvent;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.sql.SQLException;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicLong;

import static com.morsestudio.ui.Theme.*;

/** Swing presentation and event wiring for Morse Studio. */
public final class MorseStudioFrame extends JFrame {
    private final CardLayout pageLayout = new CardLayout();
    private final FadePanel pages = new FadePanel(pageLayout);
    private final JTextArea inputArea = new JTextArea();
    private final JTextArea outputArea = new JTextArea();
    private final JLabel statusLabel = new JLabel("Ready when you are");
    private final JLabel lightDot = new JLabel("●");
    private final JPanel lightCard = new JPanel(new BorderLayout());
    private final JLabel directionTitle = new JLabel();
    private final JLabel inputTitle = new JLabel();
    private final JLabel outputTitle = new JLabel();
    private final JButton textToMorseButton = new JButton("Text  →  Morse");
    private final JButton morseToTextButton = new JButton("Morse  →  Text");
    private final LocalDatabase database;
    private final UserAccount account;
    private final Runnable onLogout;
    private final TranslationHistory history;
    private final MorsePlayer player = new MorsePlayer();
    private final ExecutorService previewWorker = Executors.newSingleThreadExecutor(task -> {
        Thread thread = new Thread(task, "morse-preview");
        thread.setDaemon(true);
        return thread;
    });
    private final AtomicLong previewRevision = new AtomicLong();
    private Direction direction = Direction.TEXT_TO_MORSE;
    private boolean soundEnabled = true;
    private boolean lightEnabled = true;
    private int speed = 2;
    private javax.swing.Timer previewTimer;
    private JPanel historyList;
    private JLabel settingsSummary;
    private JPanel speedOptions;
    private javax.swing.Timer lightAnimation;
    private DefaultTableModel userTableModel;
    private JTable userTable;
    private List<UserAccount> visibleUsers = List.of();

    public MorseStudioFrame(LocalDatabase database, UserAccount account, Runnable onLogout) throws SQLException {
        super("Morse Studio");
        this.database = database;
        this.account = account;
        this.onLogout = onLogout;
        this.history = new TranslationHistory(database, account.id());
        UserSettings savedSettings = database.loadSettings(account.id());
        soundEnabled = savedSettings.soundEnabled();
        lightEnabled = savedSettings.lightEnabled();
        speed = savedSettings.speed();
        setDefaultCloseOperation(WindowConstants.EXIT_ON_CLOSE);
        setMinimumSize(new Dimension(1030, 700));
        setSize(1240, 810);
        setLocationRelativeTo(null);
        getContentPane().setBackground(BACKGROUND);
        setLayout(new BorderLayout());

        pages.setOpaque(false);
        pages.add(buildTranslatorPage(), "translate");
        pages.add(buildHistoryPage(), "history");
        pages.add(buildSettingsPage(), "settings");
        pages.add(buildReferencePage(), "reference");
        if (account.role() == UserRole.ADMIN) pages.add(buildAdminPage(), "users");
        pageLayout.show(pages, "translate");
        pages.fadeIn();
        add(buildSidebar(), BorderLayout.WEST);
        add(buildMainArea(), BorderLayout.CENTER);
        previewTimer = new javax.swing.Timer(85, e -> submitPreview());
        previewTimer.setRepeats(false);
        addWindowListener(new WindowAdapter() {
            @Override public void windowClosed(WindowEvent e) {
                player.close();
                previewWorker.shutdownNow();
            }
        });
        updateLabels();
        refreshTranslation();
    }

    private JPanel buildSidebar() {
        JPanel sidebar = new JPanel();
        sidebar.setBackground(SIDEBAR);
        sidebar.setPreferredSize(new Dimension(205, 0));
        sidebar.setLayout(new BoxLayout(sidebar, BoxLayout.Y_AXIS));
        sidebar.setBorder(new EmptyBorder(26, 16, 20, 16));

        JPanel brand = new JPanel(new FlowLayout(FlowLayout.LEFT, 11, 0));
        brand.setOpaque(false);
        JLabel mark = new JLabel("M");
        mark.setHorizontalAlignment(SwingConstants.CENTER);
        mark.setFont(new Font("Segoe UI", Font.BOLD, 23));
        mark.setForeground(BACKGROUND);
        mark.setOpaque(true);
        mark.setBackground(LIME);
        mark.setPreferredSize(new Dimension(42, 42));
        JLabel brandText = new JLabel("MORSE STUDIO");
        brandText.setFont(new Font("Segoe UI", Font.BOLD, 13));
        brandText.setForeground(TEXT);
        brand.add(mark);
        brand.add(brandText);
        brand.setAlignmentX(Component.LEFT_ALIGNMENT);
        sidebar.add(brand);
        sidebar.add(Box.createVerticalStrut(43));
        sidebar.add(sidebarCaption("WORKSPACE"));
        sidebar.add(Box.createVerticalStrut(12));
        sidebar.add(navButton("⌁", "Translator", "translate", true));
        sidebar.add(Box.createVerticalStrut(7));
        sidebar.add(navButton("◷", "History", "history", false));
        sidebar.add(Box.createVerticalStrut(7));
        if (account.role() == UserRole.ADMIN) {
            sidebar.add(navButton("♙", "Accounts", "users", false));
            sidebar.add(Box.createVerticalStrut(7));
        }
        sidebar.add(navButton("⚙", "Settings", "settings", false));
        sidebar.add(Box.createVerticalStrut(7));
        sidebar.add(navButton("▦", "Morse chart", "reference", false));
        sidebar.add(Box.createVerticalGlue());

        JPanel tip = roundedPanel(CARD, 18);
        tip.setLayout(new BoxLayout(tip, BoxLayout.Y_AXIS));
        tip.setBorder(new EmptyBorder(15, 14, 15, 14));
        JLabel tipIcon = new JLabel("✦  QUICK TIP");
        tipIcon.setFont(new Font("Segoe UI", Font.BOLD, 10));
        tipIcon.setForeground(LIME);
        JLabel tipText = new JLabel("Use / to separate words");
        tipText.setFont(new Font("Segoe UI", Font.PLAIN, 11));
        tipText.setForeground(MUTED);
        tip.add(tipIcon);
        tip.add(Box.createVerticalStrut(9));
        tip.add(tipText);
        tip.setAlignmentX(Component.LEFT_ALIGNMENT);
        sidebar.add(tip);
        sidebar.add(Box.createVerticalStrut(17));
        JLabel version = new JLabel("OFFLINE · JAVA DESKTOP");
        version.setFont(new Font("Segoe UI", Font.BOLD, 9));
        version.setForeground(new Color(110, 129, 151));
        version.setAlignmentX(Component.LEFT_ALIGNMENT);
        sidebar.add(version);
        return sidebar;
    }

    private JPanel buildMainArea() {
        JPanel main = new JPanel(new BorderLayout(0, 0));
        main.setOpaque(false);
        main.setBorder(new EmptyBorder(25, 30, 24, 30));
        JPanel top = new JPanel(new BorderLayout());
        top.setOpaque(false);
        JPanel titleBlock = new JPanel();
        titleBlock.setOpaque(false);
        titleBlock.setLayout(new BoxLayout(titleBlock, BoxLayout.Y_AXIS));
        JLabel eyebrow = label("YOUR SIGNAL, DECODED", 10, LIME, Font.BOLD);
        JLabel title = label("Morse Code Translator", 25, TEXT, Font.BOLD);
        titleBlock.add(eyebrow);
        titleBlock.add(Box.createVerticalStrut(5));
        titleBlock.add(title);
        top.add(titleBlock, BorderLayout.WEST);

        JPanel accountActions = new JPanel(new FlowLayout(FlowLayout.RIGHT, 9, 0));
        accountActions.setOpaque(false);
        JPanel profile = roundedPanel(CARD, 30);
        profile.setLayout(new FlowLayout(FlowLayout.LEFT, 8, 7));
        profile.setBorder(new EmptyBorder(3, 10, 3, 12));
        JLabel online = label("●", 10, TEAL, Font.BOLD);
        JLabel identity = label(account.username() + "  ·  " + account.role().name(), 11, TEXT, Font.BOLD);
        profile.add(online);
        profile.add(identity);
        JButton signOut = textButton("Sign out");
        signOut.addActionListener(e -> { dispose(); onLogout.run(); });
        accountActions.add(profile);
        accountActions.add(signOut);
        top.add(accountActions, BorderLayout.EAST);
        main.add(top, BorderLayout.NORTH);
        main.add(pages, BorderLayout.CENTER);
        return main;
    }

    private JPanel buildTranslatorPage() {
        JPanel page = new JPanel(new BorderLayout(0, 18));
        page.setOpaque(false);
        page.setBorder(new EmptyBorder(25, 0, 0, 0));

        JPanel intro = new JPanel(new BorderLayout());
        intro.setOpaque(false);
        JPanel copy = new JPanel();
        copy.setOpaque(false);
        copy.setLayout(new BoxLayout(copy, BoxLayout.Y_AXIS));
        directionTitle.setFont(new Font("Segoe UI", Font.BOLD, 18));
        directionTitle.setForeground(TEXT);
        JLabel hint = label("Type naturally. Your signal appears as you write.", 12, MUTED, Font.PLAIN);
        copy.add(directionTitle);
        copy.add(Box.createVerticalStrut(5));
        copy.add(hint);
        intro.add(copy, BorderLayout.WEST);

        JPanel segmented = roundedPanel(CARD, 14);
        segmented.setLayout(new GridLayout(1, 2, 3, 0));
        segmented.setBorder(new EmptyBorder(4, 4, 4, 4));
        styleButton(textToMorseButton, true);
        styleButton(morseToTextButton, false);
        textToMorseButton.addActionListener(e -> setDirection(Direction.TEXT_TO_MORSE));
        morseToTextButton.addActionListener(e -> setDirection(Direction.MORSE_TO_TEXT));
        segmented.add(textToMorseButton);
        segmented.add(morseToTextButton);
        intro.add(segmented, BorderLayout.EAST);
        page.add(intro, BorderLayout.NORTH);

        JPanel columns = new JPanel(new GridBagLayout());
        columns.setOpaque(false);
        GridBagConstraints gbc = new GridBagConstraints();
        gbc.gridy = 0;
        gbc.weighty = 1;
        gbc.fill = GridBagConstraints.BOTH;
        gbc.insets = new Insets(0, 0, 0, 12);
        gbc.weightx = 1;
        gbc.gridx = 0;
        columns.add(buildTextCard(true), gbc);
        gbc.gridx = 1;
        gbc.insets = new Insets(0, 0, 0, 0);
        columns.add(buildTextCard(false), gbc);
        page.add(columns, BorderLayout.CENTER);

        JPanel footer = new JPanel(new BorderLayout(13, 0));
        footer.setOpaque(false);
        JPanel status = roundedPanel(CARD, 15);
        status.setLayout(new BorderLayout(9, 0));
        status.setBorder(new EmptyBorder(11, 14, 11, 14));
        JLabel statusIcon = label("●", 9, TEAL, Font.BOLD);
        statusLabel.setFont(new Font("Segoe UI", Font.PLAIN, 11));
        statusLabel.setForeground(MUTED);
        status.add(statusIcon, BorderLayout.WEST);
        status.add(statusLabel, BorderLayout.CENTER);
        footer.add(status, BorderLayout.CENTER);

        lightCard.setOpaque(true);
        lightCard.setBackground(CARD);
        lightCard.setBorder(BorderFactory.createCompoundBorder(
            BorderFactory.createLineBorder(BORDER, 1, true), new EmptyBorder(8, 12, 8, 13)));
        lightDot.setFont(new Font("Segoe UI Symbol", Font.PLAIN, 17));
        lightDot.setForeground(new Color(89, 103, 123));
        JLabel lightLabel = label("SIGNAL LIGHT", 9, MUTED, Font.BOLD);
        lightCard.add(lightDot, BorderLayout.WEST);
        lightCard.add(lightLabel, BorderLayout.CENTER);
        footer.add(lightCard, BorderLayout.EAST);
        page.add(footer, BorderLayout.SOUTH);

        inputArea.setLineWrap(true);
        inputArea.setWrapStyleWord(true);
        inputArea.setFont(new Font("Segoe UI", Font.PLAIN, 16));
        inputArea.setForeground(TEXT);
        inputArea.setCaretColor(LIME);
        inputArea.setBackground(CARD);
        outputArea.setLineWrap(true);
        outputArea.setWrapStyleWord(true);
        outputArea.setFont(new Font("Consolas", Font.PLAIN, 20));
        outputArea.setForeground(LIME);
        outputArea.setBackground(CARD);
        outputArea.setEditable(false);
        inputArea.getDocument().addDocumentListener(new DocumentListener() {
            public void insertUpdate(DocumentEvent e) { schedulePreview(); }
            public void removeUpdate(DocumentEvent e) { schedulePreview(); }
            public void changedUpdate(DocumentEvent e) { schedulePreview(); }
        });
        return page;
    }

    private JPanel buildTextCard(boolean input) {
        JPanel card = roundedPanel(CARD, 20);
        card.setLayout(new BorderLayout(0, 14));
        card.setBorder(new EmptyBorder(18, 18, 17, 18));
        JPanel heading = new JPanel(new BorderLayout());
        heading.setOpaque(false);
        JLabel title = input ? inputTitle : outputTitle;
        title.setFont(new Font("Segoe UI", Font.BOLD, 12));
        title.setForeground(input ? TEXT : TEAL);
        heading.add(title, BorderLayout.WEST);
        JLabel pill = label(input ? "INPUT" : "OUTPUT", 9, MUTED, Font.BOLD);
        heading.add(pill, BorderLayout.EAST);
        card.add(heading, BorderLayout.NORTH);

        JTextArea area = input ? inputArea : outputArea;
        JScrollPane scroll = new JScrollPane(area);
        scroll.setBorder(BorderFactory.createEmptyBorder());
        scroll.getViewport().setBackground(CARD);
        scroll.setOpaque(false);
        card.add(scroll, BorderLayout.CENTER);

        JPanel bottom = new JPanel(new BorderLayout(0, 11));
        bottom.setOpaque(false);
        if (input) {
            JPanel utility = new JPanel(new BorderLayout());
            utility.setOpaque(false);
            JLabel count = label("0 characters", 10, MUTED, Font.PLAIN);
            inputArea.getDocument().addDocumentListener(new DocumentListener() {
                private void update() { count.setText(inputArea.getText().length() + " characters"); }
                public void insertUpdate(DocumentEvent e) { update(); }
                public void removeUpdate(DocumentEvent e) { update(); }
                public void changedUpdate(DocumentEvent e) { update(); }
            });
            JButton clear = textButton("Clear");
            clear.addActionListener(e -> inputArea.setText(""));
            utility.add(count, BorderLayout.WEST);
            utility.add(clear, BorderLayout.EAST);
            bottom.add(utility, BorderLayout.CENTER);
        } else {
            JPanel actions = new JPanel(new GridLayout(1, 3, 7, 0));
            actions.setOpaque(false);
            JButton copy = new JButton("▢  Copy");
            JButton play = new JButton("▶  Play signal");
            JButton save = new JButton("＋  Save");
            styleButton(copy, false);
            styleButton(play, true);
            styleButton(save, false);
            copy.addActionListener(this::copyOutput);
            play.addActionListener(e -> playSignal());
            save.addActionListener(e -> { if (saveToHistory()) statusLabel.setText("Saved to history"); });
            actions.add(copy);
            actions.add(play);
            actions.add(save);
            bottom.add(actions, BorderLayout.CENTER);
        }
        card.add(bottom, BorderLayout.SOUTH);
        return card;
    }

    private JPanel buildHistoryPage() {
        JPanel page = new JPanel(new BorderLayout(0, 18));
        page.setOpaque(false);
        page.setBorder(new EmptyBorder(28, 0, 0, 0));
        JPanel heading = new JPanel(new BorderLayout());
        heading.setOpaque(false);
        heading.add(pageHeading("Saved translations", "Your latest 50 translations are saved to your account."), BorderLayout.WEST);
        JButton clear = textButton("Clear history");
        clear.addActionListener(e -> {
            int answer = JOptionPane.showConfirmDialog(this, "Clear your saved translation history?", "Clear history", JOptionPane.YES_NO_OPTION);
            if (answer == JOptionPane.YES_OPTION) {
                try { history.clear(); refreshHistory(); }
                catch (SQLException failure) { showDatabaseError(failure); }
            }
        });
        heading.add(clear, BorderLayout.EAST);
        page.add(heading, BorderLayout.NORTH);

        historyList = new JPanel();
        historyList.setOpaque(false);
        historyList.setLayout(new BoxLayout(historyList, BoxLayout.Y_AXIS));
        JScrollPane scroll = new JScrollPane(historyList);
        scroll.setBorder(BorderFactory.createEmptyBorder());
        scroll.setOpaque(false);
        scroll.getViewport().setOpaque(false);
        page.add(scroll, BorderLayout.CENTER);
        refreshHistory();
        return page;
    }

    private JPanel buildSettingsPage() {
        JPanel page = new JPanel(new BorderLayout(0, 18));
        page.setOpaque(false);
        page.setBorder(new EmptyBorder(28, 0, 0, 0));
        page.add(pageHeading("Playback settings", "Tune the signal for your space and pace."), BorderLayout.NORTH);

        JPanel cards = new JPanel(new GridLayout(3, 1, 0, 13));
        cards.setOpaque(false);
        cards.add(settingCard("Sound effects", "Play a short tone for every dot and dash.", "Sound", () -> {
            soundEnabled = !soundEnabled; persistSettings(); refreshSettingsSummary();
        }));
        cards.add(settingCard("Signal light", "Flash the light while each signal is played.", "Light", () -> {
            lightEnabled = !lightEnabled; persistSettings(); refreshSettingsSummary(); updateLight(false);
        }));

        JPanel speedCard = roundedPanel(CARD, 19);
        speedCard.setLayout(new BorderLayout(0, 14));
        speedCard.setBorder(new EmptyBorder(17, 19, 17, 19));
        JPanel speedText = new JPanel();
        speedText.setOpaque(false);
        speedText.setLayout(new BoxLayout(speedText, BoxLayout.Y_AXIS));
        speedText.add(label("Playback speed", 14, TEXT, Font.BOLD));
        speedText.add(Box.createVerticalStrut(5));
        speedText.add(label("Choose how quickly the Morse signal plays.", 11, MUTED, Font.PLAIN));
        speedCard.add(speedText, BorderLayout.WEST);
        speedOptions = roundedPanel(CARD_LIGHT, 13);
        speedOptions.setLayout(new GridLayout(1, 3, 3, 0));
        speedOptions.setBorder(new EmptyBorder(4, 4, 4, 4));
        String[] speedNames = {"Slow", "Steady", "Fast"};
        for (int i = 1; i <= 3; i++) {
            final int selected = i;
            JButton b = new JButton(speedNames[i - 1]);
            styleButton(b, speed == i);
            b.addActionListener(e -> { speed = selected; persistSettings(); refreshSettingsSummary(); });
            speedOptions.add(b);
        }
        speedCard.add(speedOptions, BorderLayout.EAST);
        cards.add(speedCard);
        page.add(cards, BorderLayout.CENTER);
        settingsSummary = label("", 11, MUTED, Font.PLAIN);
        page.add(settingsSummary, BorderLayout.SOUTH);
        refreshSettingsSummary();
        return page;
    }

    private JPanel buildAdminPage() {
        JPanel page = new JPanel(new BorderLayout(0, 18));
        page.setOpaque(false);
        page.setBorder(new EmptyBorder(28, 0, 0, 0));
        JPanel heading = new JPanel(new BorderLayout());
        heading.setOpaque(false);
        heading.add(pageHeading("Account management", "Create and manage local accounts on this computer."), BorderLayout.WEST);
        JButton add = new JButton("＋  Add account");
        styleButton(add, true);
        add.addActionListener(e -> addAccount());
        heading.add(add, BorderLayout.EAST);
        page.add(heading, BorderLayout.NORTH);

        userTableModel = new DefaultTableModel(new Object[]{"Username", "Role"}, 0) {
            @Override public boolean isCellEditable(int row, int column) { return false; }
        };
        userTable = new JTable(userTableModel);
        userTable.setRowHeight(38);
        userTable.setFont(new Font("Segoe UI", Font.PLAIN, 12));
        userTable.setForeground(TEXT);
        userTable.setBackground(CARD);
        userTable.setSelectionBackground(CARD_LIGHT);
        userTable.setSelectionForeground(LIME);
        userTable.setGridColor(BORDER);
        userTable.setFillsViewportHeight(true);
        userTable.getTableHeader().setFont(new Font("Segoe UI", Font.BOLD, 11));
        userTable.getTableHeader().setForeground(MUTED);
        userTable.getTableHeader().setBackground(CARD_LIGHT);
        JScrollPane scroll = new JScrollPane(userTable);
        scroll.setBorder(BorderFactory.createLineBorder(BORDER, 1, true));
        scroll.getViewport().setBackground(CARD);
        page.add(scroll, BorderLayout.CENTER);

        JPanel footer = new JPanel(new BorderLayout());
        footer.setOpaque(false);
        footer.add(label("Each account has a private history and playback settings.", 11, MUTED, Font.PLAIN), BorderLayout.WEST);
        JButton remove = textButton("Remove selected account");
        remove.addActionListener(e -> removeSelectedAccount());
        footer.add(remove, BorderLayout.EAST);
        page.add(footer, BorderLayout.SOUTH);
        refreshAdminUsers();
        return page;
    }

    private void addAccount() {
        JTextField username = new JTextField(18);
        JPasswordField password = new JPasswordField(18);
        JPasswordField confirmation = new JPasswordField(18);
        JComboBox<UserRole> role = new JComboBox<>(UserRole.values());
        role.setSelectedItem(UserRole.USER);
        JPanel form = new JPanel(new GridLayout(0, 1, 0, 5));
        form.add(new JLabel("Username"));
        form.add(username);
        form.add(new JLabel("Password (at least 8 characters)"));
        form.add(password);
        form.add(new JLabel("Confirm password"));
        form.add(confirmation);
        form.add(new JLabel("Role"));
        form.add(role);
        int choice = JOptionPane.showConfirmDialog(this, form, "Create local account", JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE);
        if (choice != JOptionPane.OK_OPTION) return;
        char[] secret = password.getPassword();
        char[] confirm = confirmation.getPassword();
        try {
            if (!Arrays.equals(secret, confirm)) throw new IllegalArgumentException("The passwords do not match.");
            database.createUser(username.getText().trim(), secret, (UserRole) role.getSelectedItem());
            secret = new char[0];
            refreshAdminUsers();
            JOptionPane.showMessageDialog(this, "Account created.", "Morse Studio", JOptionPane.INFORMATION_MESSAGE);
        } catch (Exception failure) {
            String message = failure instanceof IllegalArgumentException ? failure.getMessage()
                    : failure instanceof SQLException && failure.getMessage() != null
                    && failure.getMessage().toLowerCase().contains("unique")
                    ? "That username is already taken." : "Could not create the account.";
            JOptionPane.showMessageDialog(this, message, "Could not create account", JOptionPane.ERROR_MESSAGE);
        } finally {
            Arrays.fill(secret, '\0');
            Arrays.fill(confirm, '\0');
        }
    }

    private void removeSelectedAccount() {
        int row = userTable.getSelectedRow();
        if (row < 0 || row >= visibleUsers.size()) {
            JOptionPane.showMessageDialog(this, "Select an account first.", "Morse Studio", JOptionPane.INFORMATION_MESSAGE);
            return;
        }
        UserAccount selected = visibleUsers.get(userTable.convertRowIndexToModel(row));
        if (selected.id() == account.id()) {
            JOptionPane.showMessageDialog(this, "You cannot remove the account you are using.", "Morse Studio", JOptionPane.WARNING_MESSAGE);
            return;
        }
        int choice = JOptionPane.showConfirmDialog(this,
                "Remove " + selected.username() + " and their saved history? This cannot be undone.",
                "Remove account", JOptionPane.YES_NO_OPTION, JOptionPane.WARNING_MESSAGE);
        if (choice != JOptionPane.YES_OPTION) return;
        try {
            database.deleteUser(selected.id());
            refreshAdminUsers();
        } catch (SQLException failure) {
            JOptionPane.showMessageDialog(this, failure.getMessage(), "Could not remove account", JOptionPane.ERROR_MESSAGE);
        }
    }

    private void refreshAdminUsers() {
        if (userTableModel == null) return;
        try {
            visibleUsers = database.users();
            userTableModel.setRowCount(0);
            for (UserAccount user : visibleUsers) userTableModel.addRow(new Object[]{user.username(), user.role().name()});
        } catch (SQLException failure) {
            showDatabaseError(failure);
        }
    }

    private JPanel settingCard(String title, String description, String key, Runnable toggle) {
        JPanel card = roundedPanel(CARD, 19);
        card.setLayout(new BorderLayout(15, 0));
        card.setBorder(new EmptyBorder(17, 19, 17, 19));
        JPanel text = new JPanel();
        text.setOpaque(false);
        text.setLayout(new BoxLayout(text, BoxLayout.Y_AXIS));
        text.add(label(title, 14, TEXT, Font.BOLD));
        text.add(Box.createVerticalStrut(5));
        text.add(label(description, 11, MUTED, Font.PLAIN));
        card.add(text, BorderLayout.CENTER);
        JToggleButton toggleButton = new JToggleButton(key);
        toggleButton.setSelected(key.equals("Sound") ? soundEnabled : lightEnabled);
        styleButton(toggleButton, toggleButton.isSelected());
        toggleButton.addActionListener(e -> {
            toggle.run();
            styleButton(toggleButton, toggleButton.isSelected());
            refreshSettingsSummary();
        });
        card.add(toggleButton, BorderLayout.EAST);
        return card;
    }

    private JPanel buildReferencePage() {
        JPanel page = new JPanel(new BorderLayout(0, 18));
        page.setOpaque(false);
        page.setBorder(new EmptyBorder(28, 0, 0, 0));
        page.add(pageHeading("Morse code chart", "Letters, numbers and common punctuation at a glance."), BorderLayout.NORTH);
        JPanel grid = new JPanel(new GridLayout(0, 4, 8, 8));
        grid.setOpaque(false);
        for (Map.Entry<Character, String> entry : MorseAlphabet.entries().entrySet()) {
            JPanel cell = roundedPanel(CARD, 12);
            cell.setLayout(new BorderLayout());
            cell.setBorder(new EmptyBorder(9, 12, 9, 12));
            JLabel symbol = label(String.valueOf(entry.getKey()), 15, LIME, Font.BOLD);
            JLabel code = label(entry.getValue(), 12, TEXT, Font.PLAIN);
            cell.add(symbol, BorderLayout.WEST);
            cell.add(code, BorderLayout.EAST);
            grid.add(cell);
        }
        JScrollPane scroll = new JScrollPane(grid);
        scroll.setBorder(BorderFactory.createEmptyBorder());
        scroll.setOpaque(false);
        scroll.getViewport().setOpaque(false);
        page.add(scroll, BorderLayout.CENTER);
        return page;
    }

    private JPanel navButton(String icon, String text, String page, boolean selected) {
        JPanel row = new JPanel(new BorderLayout(12, 0));
        row.setMaximumSize(new Dimension(Integer.MAX_VALUE, 43));
        row.setPreferredSize(new Dimension(173, 43));
        row.setBorder(new EmptyBorder(0, 12, 0, 8));
        row.setBackground(selected ? CARD_LIGHT : SIDEBAR);
        JLabel glyph = label(icon, 17, selected ? LIME : MUTED, Font.BOLD);
        JLabel name = label(text, 12, selected ? TEXT : MUTED, selected ? Font.BOLD : Font.PLAIN);
        row.add(glyph, BorderLayout.WEST);
        row.add(name, BorderLayout.CENTER);
        row.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        row.addMouseListener(new java.awt.event.MouseAdapter() {
            @Override public void mouseClicked(java.awt.event.MouseEvent e) { showPage(page); }
            @Override public void mouseEntered(java.awt.event.MouseEvent e) { if (!selected) animateBackground(row, CARD); }
            @Override public void mouseExited(java.awt.event.MouseEvent e) { if (!selected) animateBackground(row, SIDEBAR); }
        });
        row.setAlignmentX(Component.LEFT_ALIGNMENT);
        return row;
    }

    private void showPage(String page) {
        pageLayout.show(pages, page);
        pages.fadeIn();
        if ("users".equals(page)) refreshAdminUsers();
        pages.revalidate();
        pages.repaint();
    }

    private JPanel pageHeading(String title, String subtitle) {
        JPanel p = new JPanel();
        p.setOpaque(false);
        p.setLayout(new BoxLayout(p, BoxLayout.Y_AXIS));
        p.add(label(title, 20, TEXT, Font.BOLD));
        p.add(Box.createVerticalStrut(5));
        p.add(label(subtitle, 12, MUTED, Font.PLAIN));
        return p;
    }

    private JLabel sidebarCaption(String value) {
        JLabel caption = label(value, 9, new Color(113, 132, 154), Font.BOLD);
        caption.setAlignmentX(Component.LEFT_ALIGNMENT);
        return caption;
    }

    private JPanel roundedPanel(Color color, int radius) {
        return new RoundedPanel(color, radius);
    }

    private JLabel label(String value, int size, Color color, int weight) {
        JLabel label = new JLabel(value);
        label.setFont(new Font("Segoe UI", weight, size));
        label.setForeground(color);
        return label;
    }

    private JButton textButton(String text) {
        JButton button = new JButton(text);
        button.setFont(new Font("Segoe UI", Font.BOLD, 11));
        button.setForeground(MUTED);
        button.setBorderPainted(false);
        button.setContentAreaFilled(false);
        button.setFocusPainted(false);
        button.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        return button;
    }

    private void styleButton(AbstractButton button, boolean active) {
        button.setFont(new Font("Segoe UI", Font.BOLD, 11));
        button.setForeground(active ? BACKGROUND : MUTED);
        button.setBackground(active ? LIME : CARD_LIGHT);
        button.setOpaque(true);
        button.setBorder(BorderFactory.createEmptyBorder(10, 13, 10, 13));
        button.setBorderPainted(false);
        button.setFocusPainted(false);
        button.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
    }

    private void setDirection(Direction next) {
        if (direction == next) return;
        String oldInput = inputArea.getText();
        direction = next;
        if (oldInput.isBlank()) {
            inputArea.setText("");
        } else {
            String converted = direction == Direction.MORSE_TO_TEXT
                ? MorseCodec.encode(oldInput).output()
                : MorseCodec.decode(oldInput).output();
            inputArea.setText(converted);
        }
        styleButton(textToMorseButton, direction == Direction.TEXT_TO_MORSE);
        styleButton(morseToTextButton, direction == Direction.MORSE_TO_TEXT);
        updateLabels();
        refreshTranslation();
    }

    private void updateLabels() {
        if (direction == Direction.TEXT_TO_MORSE) {
            directionTitle.setText("Turn words into signals");
            inputTitle.setText("Your message");
            outputTitle.setText("Morse code");
            inputArea.setFont(new Font("Segoe UI", Font.PLAIN, 16));
            outputArea.setFont(new Font("Consolas", Font.PLAIN, 20));
        } else {
            directionTitle.setText("Decode a Morse message");
            inputTitle.setText("Morse input");
            outputTitle.setText("Decoded message");
            inputArea.setFont(new Font("Consolas", Font.PLAIN, 17));
            outputArea.setFont(new Font("Segoe UI", Font.PLAIN, 18));
        }
    }

    private void schedulePreview() {
        previewRevision.incrementAndGet();
        previewTimer.restart();
    }

    private void refreshTranslation() {
        long revision = previewRevision.incrementAndGet();
        String source = inputArea.getText();
        Direction translationDirection = direction;
        previewWorker.execute(() -> {
            TranslationResult result = translate(source, translationDirection);
            SwingUtilities.invokeLater(() -> applyPreview(revision, source, translationDirection, result));
        });
    }

    private void submitPreview() {
        long revision = previewRevision.get();
        String source = inputArea.getText();
        Direction translationDirection = direction;
        previewWorker.execute(() -> {
            TranslationResult result = translate(source, translationDirection);
            SwingUtilities.invokeLater(() -> applyPreview(revision, source, translationDirection, result));
        });
    }

    private TranslationResult translate(String source, Direction translationDirection) {
        return translationDirection == Direction.TEXT_TO_MORSE
            ? MorseCodec.encode(source)
            : MorseCodec.decode(source);
    }

    private void applyPreview(long revision, String source, Direction translationDirection, TranslationResult result) {
        if (revision != previewRevision.get() || translationDirection != direction || !isDisplayable()) return;
        outputArea.setText(result.output());
        statusLabel.setText(source.isBlank() ? "Ready when you are" : result.message());
    }

    private void copyOutput(ActionEvent event) {
        if (outputArea.getText().isBlank()) {
            statusLabel.setText("There is no output to copy yet");
            return;
        }
        Toolkit.getDefaultToolkit().getSystemClipboard().setContents(new StringSelection(outputArea.getText()), null);
        statusLabel.setText("Copied to clipboard");
        saveToHistory();
    }

    private boolean saveToHistory() {
        if (inputArea.getText().isBlank() || outputArea.getText().isBlank()) return false;
        try {
            history.add(new TranslationRecord(inputArea.getText(), outputArea.getText(), direction,
                java.time.LocalTime.now().format(java.time.format.DateTimeFormatter.ofPattern("h:mm a"))));
            refreshHistory();
            return true;
        } catch (SQLException failure) {
            showDatabaseError(failure);
            return false;
        }
    }

    private void refreshHistory() {
        if (historyList == null) return;
        historyList.removeAll();
        List<TranslationRecord> recent;
        try {
            recent = history.recent();
        } catch (SQLException failure) {
            showDatabaseError(failure);
            recent = List.of();
        }
        if (recent.isEmpty()) {
            JPanel empty = roundedPanel(CARD, 18);
            empty.setLayout(new BorderLayout());
            empty.setBorder(new EmptyBorder(25, 22, 25, 22));
            empty.add(label("No translations yet. Copy an output to save it here.", 13, MUTED, Font.PLAIN), BorderLayout.CENTER);
            historyList.add(empty);
        } else {
            for (TranslationRecord item : recent) {
                JPanel row = roundedPanel(CARD, 16);
                row.setLayout(new BorderLayout(16, 0));
                row.setBorder(new EmptyBorder(15, 17, 15, 17));
                JPanel main = new JPanel();
                main.setOpaque(false);
                main.setLayout(new BoxLayout(main, BoxLayout.Y_AXIS));
                main.add(label(item.direction() == Direction.TEXT_TO_MORSE ? "TEXT  →  MORSE" : "MORSE  →  TEXT", 9, TEAL, Font.BOLD));
                main.add(Box.createVerticalStrut(6));
                main.add(label(truncate(item.input(), 46), 13, TEXT, Font.BOLD));
                main.add(Box.createVerticalStrut(4));
                main.add(label(truncate(item.output(), 58), 12, LIME, Font.PLAIN));
                row.add(main, BorderLayout.CENTER);
                JPanel right = new JPanel();
                right.setOpaque(false);
                right.setLayout(new BoxLayout(right, BoxLayout.Y_AXIS));
                right.add(label(item.time(), 10, MUTED, Font.PLAIN));
                JButton restore = textButton("Use again ↗");
                restore.addActionListener(e -> {
                    direction = item.direction();
                    styleButton(textToMorseButton, direction == Direction.TEXT_TO_MORSE);
                    styleButton(morseToTextButton, direction == Direction.MORSE_TO_TEXT);
                    updateLabels();
                    inputArea.setText(item.input());
                    showPage("translate");
                });
                right.add(Box.createVerticalStrut(7));
                right.add(restore);
                row.add(right, BorderLayout.EAST);
                row.setMaximumSize(new Dimension(Integer.MAX_VALUE, 112));
                row.setAlignmentX(Component.LEFT_ALIGNMENT);
                historyList.add(row);
                historyList.add(Box.createVerticalStrut(9));
            }
        }
        historyList.revalidate();
        historyList.repaint();
    }

    private String truncate(String text, int max) { return text.length() > max ? text.substring(0, max - 1) + "…" : text; }

    private void playSignal() {
        String code = outputArea.getText().trim();
        if (code.isEmpty()) { statusLabel.setText("Enter a message to play its signal"); return; }
        int dotMillis = speed == 1 ? 300 : speed == 2 ? 180 : 90;
        PlaybackSettings settings = new PlaybackSettings(soundEnabled, lightEnabled, dotMillis);
        player.play(code, settings, new MorsePlayer.Listener() {
            @Override public void onLight(boolean enabled) {
                SwingUtilities.invokeLater(() -> updateLight(enabled));
            }
            @Override public void onStatus(String message) {
                SwingUtilities.invokeLater(() -> statusLabel.setText(message));
            }
        });
    }

    private void updateLight(boolean active) {
        boolean on = active && lightEnabled;
        Color targetCard = on ? new Color(43, 63, 58) : CARD;
        Color targetDot = on ? LIME : new Color(89, 103, 123);
        if (lightAnimation != null && lightAnimation.isRunning()) lightAnimation.stop();
        Color startCard = lightCard.getBackground();
        Color startDot = lightDot.getForeground();
        int[] step = {0};
        lightAnimation = new javax.swing.Timer(18, event -> {
            step[0]++;
            float progress = Math.min(1f, step[0] / 6f);
            lightCard.setBackground(mix(startCard, targetCard, progress));
            lightDot.setForeground(mix(startDot, targetDot, progress));
            lightCard.repaint();
            if (progress >= 1f) ((javax.swing.Timer) event.getSource()).stop();
        });
        lightAnimation.start();
    }

    private void animateBackground(JPanel panel, Color target) {
        Object current = panel.getClientProperty("backgroundAnimation");
        if (current instanceof javax.swing.Timer timer && timer.isRunning()) timer.stop();
        Color start = panel.getBackground();
        int[] step = {0};
        javax.swing.Timer timer = new javax.swing.Timer(15, event -> {
            step[0]++;
            float progress = Math.min(1f, step[0] / 7f);
            panel.setBackground(mix(start, target, progress));
            if (progress >= 1f) ((javax.swing.Timer) event.getSource()).stop();
        });
        panel.putClientProperty("backgroundAnimation", timer);
        timer.start();
    }

    private Color mix(Color from, Color to, float progress) {
        int red = Math.round(from.getRed() + (to.getRed() - from.getRed()) * progress);
        int green = Math.round(from.getGreen() + (to.getGreen() - from.getGreen()) * progress);
        int blue = Math.round(from.getBlue() + (to.getBlue() - from.getBlue()) * progress);
        return new Color(red, green, blue);
    }

    private void refreshSettingsSummary() {
        if (settingsSummary == null) return;
        String speedName = speed == 1 ? "Slow" : speed == 2 ? "Steady" : "Fast";
        settingsSummary.setText("Sound " + onOff(soundEnabled) + "     ·     Signal light " + onOff(lightEnabled) + "     ·     " + speedName + " playback");
        if (speedOptions != null) {
            for (int i = 0; i < speedOptions.getComponentCount(); i++) {
                styleButton((AbstractButton) speedOptions.getComponent(i), i + 1 == speed);
            }
        }
    }

    private void persistSettings() {
        try {
            database.saveSettings(account.id(), new UserSettings(soundEnabled, lightEnabled, speed));
        } catch (SQLException failure) {
            showDatabaseError(failure);
        }
    }

    private void showDatabaseError(Exception failure) {
        JOptionPane.showMessageDialog(this,
                "Could not save local data. Please try again.\n" + failure.getMessage(),
                "Local database error", JOptionPane.ERROR_MESSAGE);
    }

    private String onOff(boolean enabled) { return enabled ? "on" : "off"; }

}
