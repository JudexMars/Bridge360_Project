package bridge360.adapter.jdbc;

import bridge360.application.port.RelocationRepository;
import bridge360.application.port.StorageException;
import bridge360.domain.ChecklistItem;

import java.sql.SQLException;
import java.util.List;

record JdbcRelocationRepository(Jdbc db) implements RelocationRepository {
    @Override
    public void createChecklist(long applicationId, List<String> itemNames) {
        try (var statement = db.connection().prepareStatement("""
                INSERT INTO relocation_items (application_id, item_name, completed)
                VALUES (?, ?, FALSE)
                """)) {
            if (db.connection().getAutoCommit()) {
                throw new SQLException("Checklist creation requires an offer confirmation transaction");
            }
            for (String name : itemNames) {
                statement.setLong(1, applicationId);
                statement.setString(2, name);
                statement.addBatch();
            }
            statement.executeBatch();
        } catch (SQLException failure) {
            throw new StorageException(failure);
        }
    }

    @Override
    public List<ChecklistItem> findItems(long applicationId) {
        return db.list("""
                SELECT item_name, completed FROM relocation_items
                WHERE application_id = ? ORDER BY item_name
                """, row -> new ChecklistItem(applicationId, row.getString("item_name"),
                row.getBoolean("completed")), applicationId);
    }

    @Override
    public boolean markCompleted(long applicationId, String itemName) {
        return db.executeUpdate("""
                UPDATE relocation_items SET completed = TRUE
                WHERE application_id = ? AND item_name = ?
                """, applicationId, itemName) == 1;
    }
}
