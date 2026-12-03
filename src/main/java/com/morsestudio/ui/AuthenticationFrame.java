package com.morsestudio.ui;

import com.morsestudio.data.LocalDatabase;
import com.morsestudio.model.UserAccount;
import com.morsestudio.model.UserRole;

import javax.swing.*;
import javax.swing.border.EmptyBorder;
import java.awt.*;
import java.sql.SQLException;
import java.util.Arrays;
import java.util.Optional;

import static com.morsestudio.ui.Theme.*;

/** First-run admin setup and local account sign-in. */
public final class AuthenticationFrame extends JFrame {
    private final LocalDatabase database;
    private final JTextField usernameField = new JTextField(20);
    private final JPasswordField passwordField = new JPasswordField(20);
    private final JPasswordField confirmField = new JPasswordField(20);
    private final char passwordEchoChar = passwordField.getEchoChar();
    private final char confirmEchoChar = confirmField.getEchoChar();
    private final JLabel title = new JLabel();
    private final JLabel subtitle = new JLabel();
    private final JLabel message = new JLabel(" ");
    private final JPanel fields = new JPanel();
    private FadePanel page;
    private boolean setupMode;
    private boolean registrationMode;
    private JButton submitButton;
    private JButton modeButton;

    public AuthenticationFrame(LocalDatabase database) throws SQLException {
        super("Morse Studio · Sign in");
        this.database = database;
        setDefaultCloseOperation(WindowConstants.EXIT_ON_CLOSE);
        setMinimumSize(new Dimension(540, 610));
        setSize(580, 680);
        setLocationRelativeTo(null);
        getContentPane().setBackground(BACKGROUND);
        page = buildPage();
        setContentPane(page);
        setupMode = !database.hasUsers();
        refreshMode();
    }

    private FadePanel buildPage() {
        FadePanel page = new FadePanel(new GridBagLayout());
        page.setBackground(BACKGROUND);
        page.setBorder(new EmptyBorder(30, 38, 30, 38));

        RoundedPanel card = new RoundedPanel(CARD, 24);
        card.setLayout(new BoxLayout(card, BoxLayout.Y_AXIS));
        card.setBorder(new EmptyBorder(32, 38, 32, 38));
        card.setPreferredSize(new Dimension(430, 540));

        JPanel brand = new JPanel(new FlowLayout(FlowLayout.LEFT, 11, 0));
        brand.setOpaque(false);
        JLabel mark = new JLabel("M", SwingConstants.CENTER);
        mark.setFont(new Font("Segoe UI", Font.BOLD, 22));
        mark.setForeground(BACKGROUND);
        mark.setOpaque(true);
        mark.setBackground(LIME);
        mark.setPreferredSize(new Dimension(42, 42));
        JLabel brandName = new JLabel("MORSE STUDIO");
        brandName.setFont(new Font("Segoe UI", Font.BOLD, 13));
        brandName.setForeground(TEXT);
        brand.add(mark);
        brand.add(brandName);
        brand.setAlignmentX(Component.LEFT_ALIGNMENT);
        card.add(brand);
        card.add(Box.createVerticalStrut(31));

        title.setFont(new Font("Segoe UI", Font.BOLD, 23));
        title.setForeground(TEXT);
        title.setAlignmentX(Component.LEFT_ALIGNMENT);
        subtitle.setFont(new Font("Segoe UI", Font.PLAIN, 12));
        subtitle.setForeground(MUTED);
        subtitle.setAlignmentX(Component.LEFT_ALIGNMENT);
        card.add(title);
        card.add(Box.createVerticalStrut(7));
        card.add(subtitle);
        card.add(Box.createVerticalStrut(24));

        fields.setOpaque(false);
        fields.setLayout(new BoxLayout(fields, BoxLayout.Y_AXIS));
        fields.setAlignmentX(Component.LEFT_ALIGNMENT);
        card.add(fields);
        message.setFont(new Font("Segoe UI", Font.PLAIN, 11));
        message.setForeground(new Color(255, 197, 112));
        message.setAlignmentX(Component.LEFT_ALIGNMENT);
        card.add(Box.createVerticalStrut(10));
        card.add(message);
        card.add(Box.createVerticalGlue());

        submitButton = new JButton();
        submitButton.setFont(new Font("Segoe UI", Font.BOLD, 12));
        submitButton.setForeground(BACKGROUND);
        submitButton.setBackground(LIME);
        submitButton.setOpaque(true);
        submitButton.setBorderPainted(false);
        submitButton.setFocusPainted(false);
        submitButton.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        submitButton.setAlignmentX(Component.LEFT_ALIGNMENT);
        submitButton.setMaximumSize(new Dimension(Integer.MAX_VALUE, 44));
        submitButton.addActionListener(e -> submit());
        card.add(submitButton);

        modeButton = new JButton();
        modeButton.setFont(new Font("Segoe UI", Font.BOLD, 11));
        modeButton.setForeground(TEAL);
        modeButton.setBorderPainted(false);
        modeButton.setContentAreaFilled(false);
        modeButton.setFocusPainted(false);
        modeButton.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        modeButton.setAlignmentX(Component.LEFT_ALIGNMENT);
        modeButton.addActionListener(e -> {
            passwordField.setText("");
            confirmField.setText("");
            registrationMode = !registrationMode;
            refreshMode();
        });
        card.add(Box.createVerticalStrut(4));
        card.add(modeButton);

        JLabel footer = new JLabel("LOCAL ACCOUNTS  ·  DATA STAYS ON THIS COMPUTER");
        footer.setFont(new Font("Segoe UI", Font.BOLD, 9));
        footer.setForeground(new Color(112, 130, 152));
        footer.setAlignmentX(Component.LEFT_ALIGNMENT);
        card.add(Box.createVerticalStrut(18));
        card.add(footer);
        page.add(card);
        return page;
    }

    private void refreshMode() {
        fields.removeAll();
        passwordField.setEchoChar(passwordEchoChar);
        confirmField.setEchoChar(confirmEchoChar);
        addField("USERNAME", usernameField);
        addField("PASSWORD", passwordField);
        if (setupMode || registrationMode) addField("CONFIRM PASSWORD", confirmField);
        title.setText(setupMode ? "Set up your administrator" : registrationMode ? "Create your account" : "Welcome back");
        subtitle.setText(setupMode
                ? "Create the first admin account for this computer."
                : registrationMode ? "Register a local account to save your own history."
                : "Sign in to see your personal translations and settings.");
        message.setText(" ");
        submitButton.setText(setupMode ? "Create administrator" : registrationMode ? "Create account" : "Sign in");
        modeButton.setVisible(!setupMode);
        modeButton.setText(registrationMode ? "Already have an account? Sign in" : "New here? Create an account");
        fields.revalidate();
        fields.repaint();
        revalidate();
        repaint();
        if (page != null) page.fadeIn();
    }

    private void addField(String label, JTextField field) {
        JLabel caption = new JLabel(label);
        caption.setFont(new Font("Segoe UI", Font.BOLD, 9));
        caption.setForeground(MUTED);
        caption.setAlignmentX(Component.LEFT_ALIGNMENT);
        field.setFont(new Font("Segoe UI", Font.PLAIN, 14));
        field.setForeground(TEXT);
        field.setCaretColor(LIME);
        field.setBackground(CARD_LIGHT);
        field.setBorder(new EmptyBorder(11, 12, 11, 12));
        JComponent control = field;
        if (field instanceof JPasswordField secret) {
            JPanel row = new JPanel(new BorderLayout());
            row.setBackground(CARD_LIGHT);
            row.setMaximumSize(new Dimension(Integer.MAX_VALUE, 42));
            row.setAlignmentX(Component.LEFT_ALIGNMENT);
            secret.setBorder(new EmptyBorder(11, 12, 11, 5));
            JButton reveal = new JButton("Show");
            reveal.setFont(new Font("Segoe UI", Font.BOLD, 10));
            reveal.setForeground(TEAL);
            reveal.setBorderPainted(false);
            reveal.setContentAreaFilled(false);
            reveal.setFocusPainted(false);
            reveal.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            reveal.addActionListener(e -> {
                boolean visible = secret.getEchoChar() != 0;
                secret.setEchoChar(visible ? (field == passwordField ? passwordEchoChar : confirmEchoChar) : 0);
                reveal.setText(visible ? "Show" : "Hide");
            });
            row.add(secret, BorderLayout.CENTER);
            row.add(reveal, BorderLayout.EAST);
            control = row;
        } else {
            field.setMaximumSize(new Dimension(Integer.MAX_VALUE, 42));
            field.setAlignmentX(Component.LEFT_ALIGNMENT);
        }
        fields.add(caption);
        fields.add(Box.createVerticalStrut(6));
        fields.add(control);
        fields.add(Box.createVerticalStrut(15));
    }

    private void submit() {
        String username = usernameField.getText().trim();
        char[] password = passwordField.getPassword();
        try {
            if (setupMode || registrationMode) {
                char[] confirmation = confirmField.getPassword();
                try {
                    if (!Arrays.equals(password, confirmation)) {
                        message.setText("The passwords do not match.");
                        return;
                    }
                    UserRole role = setupMode ? UserRole.ADMIN : UserRole.USER;
                    UserAccount created = database.createUser(username, password, role);
                    password = new char[0];
                    launchStudio(created);
                } finally {
                    Arrays.fill(confirmation, '\0');
                }
            } else {
                Optional<UserAccount> account = database.authenticate(username, password);
                password = new char[0];
                if (account.isEmpty()) {
                    message.setText("Username or password is incorrect.");
                    passwordField.setText("");
                    return;
                }
                launchStudio(account.get());
            }
        } catch (IllegalArgumentException invalid) {
            message.setText(invalid.getMessage());
        } catch (Exception failure) {
            String details = failure instanceof SQLException && failure.getMessage() != null
                    && failure.getMessage().toLowerCase().contains("unique")
                    ? "That username is already taken." : "Could not save the account. Please try again.";
            message.setText(details);
        } finally {
            Arrays.fill(password, '\0');
        }
    }

    private void launchStudio(UserAccount account) {
        try {
            MorseStudioFrame studio = new MorseStudioFrame(database, account, this::returnToLogin);
            setVisible(false);
            studio.setVisible(true);
        } catch (SQLException failure) {
            JOptionPane.showMessageDialog(this, "Could not load your local settings.", "Database error", JOptionPane.ERROR_MESSAGE);
        }
    }

    private void returnToLogin() {
        passwordField.setText("");
        try {
            setupMode = false;
            registrationMode = false;
            refreshMode();
            setVisible(true);
        } catch (Exception ignored) {
            setVisible(true);
        }
    }
}
