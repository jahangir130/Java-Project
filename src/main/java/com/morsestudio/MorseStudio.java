package com.morsestudio;

import com.morsestudio.data.LocalDatabase;
import com.morsestudio.ui.AuthenticationFrame;
import javax.swing.JOptionPane;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;

public final class MorseStudio {
    private MorseStudio() { }

    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> {
            try {
                UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName());
            } catch (Exception ignored) { }
            try {
                LocalDatabase database = new LocalDatabase();
                new AuthenticationFrame(database).setVisible(true);
            } catch (Exception failure) {
                JOptionPane.showMessageDialog(null,
                        "Morse Studio could not open its local database.\n" + failure.getMessage(),
                        "Startup error", JOptionPane.ERROR_MESSAGE);
            }
        });
    }
}
