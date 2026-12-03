package com.morsestudio.history;

import com.morsestudio.data.LocalDatabase;
import com.morsestudio.model.TranslationRecord;
import java.sql.SQLException;
import java.util.List;

public final class TranslationHistory {
    private static final int DISPLAY_LIMIT = 50;
    private final LocalDatabase database;
    private final long userId;

    public TranslationHistory(LocalDatabase database, long userId) {
        this.database = database;
        this.userId = userId;
    }

    public void add(TranslationRecord record) throws SQLException {
        database.saveTranslation(userId, record);
    }

    public List<TranslationRecord> recent() throws SQLException {
        return database.recentTranslations(userId, DISPLAY_LIMIT);
    }

    public void clear() throws SQLException {
        database.clearTranslations(userId);
    }
}
