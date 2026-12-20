package bridge360.adapter.jdbc;

import bridge360.application.port.StorageException;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/** A request-scoped view of the connection owned by Database.transaction. */
record Jdbc(Connection connection) {
    // Most reads are short lists such as status histories and relocation items.
    private static final int INITIAL_ROW_CAPACITY = 4;

    @FunctionalInterface
    public interface Row<T> {
        T read(ResultSet row) throws SQLException;
    }

    public <T> List<T> list(String query, Row<T> mapper, Object... args) {
        try (var sql = connection.prepareStatement(query)) {
            bind(sql, args);
            try (var rows = sql.executeQuery()) {
                List<T> result = new ArrayList<>(INITIAL_ROW_CAPACITY);
                while (rows.next()) {
                    result.add(mapper.read(rows));
                }
                return result;
            }
        } catch (SQLException failure) {
            throw new StorageException(failure);
        }
    }

    public <T> Optional<T> first(String query, Row<T> mapper, Object... args) {
        try (var sql = connection.prepareStatement(query)) {
            bind(sql, args);
            try (var rows = sql.executeQuery()) {
                return rows.next() ? Optional.of(mapper.read(rows)) : Optional.empty();
            }
        } catch (SQLException failure) {
            throw new StorageException(failure);
        }
    }

    long insert(String query, Object... args) {
        try (var sql = connection.prepareStatement(query, Statement.RETURN_GENERATED_KEYS)) {
            bind(sql, args);
            sql.executeUpdate();
            try (var keys = sql.getGeneratedKeys()) {
                if (!keys.next()) {
                    throw new SQLException("Missing generated id");
                }
                return keys.getLong(1);
            }
        } catch (SQLException failure) {
            throw new StorageException(failure);
        }
    }

    void update(String query, Object... args) {
        if (executeUpdate(query, args) != 1) {
            throw new IllegalStateException("Expected a single affected row");
        }
    }

    int executeUpdate(String query, Object... args) {
        try (var sql = connection.prepareStatement(query)) {
            bind(sql, args);
            return sql.executeUpdate();
        } catch (SQLException failure) {
            throw new StorageException(failure);
        }
    }

    private static void bind(PreparedStatement sql, Object[] args) throws SQLException {
        for (int i = 0; i < args.length; i++) {
            sql.setObject(i + 1, args[i]);
        }
    }
}
