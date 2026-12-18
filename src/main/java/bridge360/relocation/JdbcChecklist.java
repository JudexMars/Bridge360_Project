package bridge360.relocation;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;

public final class JdbcChecklist implements ChecklistCreator {
    private static final List<String> ITEM_NAMES = List.of(
            "разрешение на работу", "виза", "жильё", "первичное обустройство");

    public record Item(String name, boolean completed) {}

    public record Summary(List<Item> items, int completed, int remaining, int completionPercent) {}

    @Override
    public void createChecklist(Connection connection, long applicationId) throws SQLException {
        if (connection.getAutoCommit()) {
            throw new SQLException("Checklist creation requires an offer confirmation transaction");
        }
        try (PreparedStatement statement = connection.prepareStatement("""
                INSERT INTO relocation_items (application_id, item_name, completed)
                VALUES (?, ?, FALSE)
                """)) {
            for (String name : ITEM_NAMES) {
                statement.setLong(1, applicationId);
                statement.setString(2, name);
                statement.addBatch();
            }
            statement.executeBatch();
        }
    }

    public List<Item> findItems(Connection connection, long applicationId) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement("""
                SELECT item_name, completed FROM relocation_items
                WHERE application_id = ? ORDER BY item_name
                """)) {
            statement.setLong(1, applicationId);
            try (var rows = statement.executeQuery()) {
                List<Item> items = new ArrayList<>();
                while (rows.next()) {
                    items.add(new Item(rows.getString("item_name"), rows.getBoolean("completed")));
                }
                return List.copyOf(items);
            }
        }
    }

    public Summary getSummary(Connection connection, long applicationId) throws SQLException {
        List<Item> items = findItems(connection, applicationId);
        int completed = (int) items.stream().filter(Item::completed).count();
        int remaining = items.size() - completed;
        int completionPercent = items.isEmpty() ? 0 : 100 * completed / items.size();
        return new Summary(items, completed, remaining, completionPercent);
    }

    public boolean completeItem(Connection connection, long applicationId, String itemName)
            throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement("""
                UPDATE relocation_items SET completed = TRUE
                WHERE application_id = ? AND item_name = ?
                """)) {
            statement.setLong(1, applicationId);
            statement.setString(2, itemName);
            return statement.executeUpdate() == 1;
        }
    }
}
