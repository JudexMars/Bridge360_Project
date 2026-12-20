package bridge360.adapter.jdbc;

import bridge360.application.port.StorageException;
import bridge360.domain.ChecklistItem;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class DatabaseTest {
    private static final List<String> ITEMS =
            List.of("виза", "жильё", "первичное обустройство", "разрешение на работу");

    private static JdbcRelocationRepository relocation(Connection connection) {
        return new JdbcRelocationRepository(new Jdbc(connection));
    }

    private Database db;
    private String url;

    @AfterEach
    void close() {
        db.close();
    }

    private Database reopen() {
        db.close();
        db = new Database(url);
        return db;
    }

    @BeforeEach
    void prepare(@TempDir Path directory) throws SQLException {
        url = "jdbc:h2:file:" + directory.resolve("bridge360");
        db = new Database(url);
        db.transaction(connection -> {
            try (var sql = connection.createStatement()) {
                sql.executeUpdate("""
                        INSERT INTO vacancies (company_id, title, specialization, min_experience_years,
                                               salary_budget_max)
                        VALUES (1, 'Developer', 'Java', 3, 200000)
                        """);
                sql.executeUpdate("""
                        INSERT INTO candidates (name, specialization, experience_years, salary_expectation)
                        VALUES ('Иван', 'Java', 4, 180000)
                        """);
                sql.executeUpdate("INSERT INTO applications (vacancy_id, candidate_id) VALUES (1, 1)");
                sql.executeUpdate("UPDATE applications SET status = 'accepted' WHERE id = 1");
                sql.executeUpdate("""
                        INSERT INTO application_history (application_id, from_status, to_status, actor_role)
                        VALUES (1, NULL, 'proposed', 'recruiter'), (1, 'proposed', 'accepted', 'company')
                        """);
            }
            return null;
        });
    }

    @Test
    void upgradePreservesExistingHiringDataAndRemovesCentRounding() throws SQLException {
        db.transaction(connection -> {
            confirmOffer(connection);
            try (var sql = connection.createStatement()) {
                sql.execute("ALTER TABLE vacancies ALTER COLUMN salary_budget_max SET DATA TYPE DECIMAL(19,2)");
                sql.execute("ALTER TABLE candidates ALTER COLUMN salary_expectation SET DATA TYPE DECIMAL(19,2)");
                sql.executeUpdate("UPDATE candidates SET salary_expectation = 179999.99");
            }
            return null;
        });
        reopen().transaction(connection -> {
            assertEquals("1", scalar(connection,
                    "SELECT COUNT(*) FROM candidates WHERE salary_expectation = 179999.99"));
            assertEquals("1", scalar(connection, "SELECT COUNT(*) FROM vacancies WHERE salary_budget_max = 200000"));
            try (var sql = connection.createStatement()) {
                sql.executeUpdate("UPDATE candidates SET salary_expectation = 10.102");
                sql.executeUpdate("UPDATE vacancies SET salary_budget_max = 10.101");
            }
            return null;
        });
        reopen().transaction(connection -> {
            assertEquals("10.102", scalar(connection, "SELECT salary_expectation FROM candidates"));
            assertEquals("10.101", scalar(connection, "SELECT salary_budget_max FROM vacancies"));
            assertEquals("offer_confirmed", scalar(connection, "SELECT status FROM applications"));
            assertEquals("3", scalar(connection, "SELECT COUNT(*) FROM application_history"));
            assertEquals(4, relocation(connection).findItems(1).size());
            return null;
        });
        assertRejected("23513", "UPDATE vacancies SET salary_budget_max = 0");
    }

    @Test
    void restartKeepsRowsAndDoesNotOverwriteCompanies() throws SQLException {
        db.transaction(connection -> {
            try (var sql = connection.createStatement()) {
                sql.executeUpdate("UPDATE companies SET name = 'Новое имя' WHERE id = 1");
            }
            confirmOffer(connection);
            return relocation(connection).markCompleted(1, "виза");
        });

        reopen().transaction(connection -> {
            assertEquals("2", scalar(connection, "SELECT COUNT(*) FROM companies"));
            assertEquals("Новое имя", scalar(connection, "SELECT name FROM companies WHERE id = 1"));
            assertEquals("offer_confirmed", scalar(connection, "SELECT status FROM applications"));
            assertEquals("3", scalar(connection, "SELECT COUNT(changed_at) FROM application_history"));
            assertEquals(1, relocation(connection).findItems(1).stream().filter(ChecklistItem::completed).count());
            return null;
        });
    }

    @Test
    void sqlFailureRollsBackStatusHistoryAndAllFourItems() throws SQLException {
        var failure = assertThrows(StorageException.class, () -> db.transaction(connection -> {
            confirmOffer(connection);
            relocation(connection).createChecklist(1, ITEMS);
            return null;
        }));
        assertEquals("23505", assertInstanceOf(SQLException.class, failure.getCause()).getSQLState());
        db.transaction(connection -> {
            assertEquals("accepted", scalar(connection, "SELECT status FROM applications"));
            assertEquals("2", scalar(connection, "SELECT COUNT(*) FROM application_history"));
            assertTrue(relocation(connection).findItems(1).isEmpty());
            return null;
        });
    }

    @Test
    void schemaRejectsDuplicatePairUnknownCompanyAndInvalidFields() {
        assertRejected("23505", "INSERT INTO applications (vacancy_id, candidate_id) VALUES (1, 1)");
        assertRejected("23506", "UPDATE vacancies SET company_id = 99");
        assertRejected("23513", "UPDATE vacancies SET salary_budget_max = 0");
        assertRejected("23513", "UPDATE candidates SET experience_years = -1");
        assertRejected("23513", "UPDATE applications SET status = 'closed'");
        assertRejected("23513", """
                INSERT INTO application_history (application_id, from_status, to_status, actor_role, reason)
                VALUES (1, 'proposed', 'rejected', 'company', '  ')
                """);
    }

    private static void confirmOffer(Connection connection) throws SQLException {
        try (var sql = connection.createStatement()) {
            sql.executeUpdate("UPDATE applications SET status = 'offer_confirmed' WHERE id = 1");
            sql.executeUpdate("""
                    INSERT INTO application_history (application_id, from_status, to_status, actor_role)
                    VALUES (1, 'accepted', 'offer_confirmed', 'company')
                    """);
        }
        relocation(connection).createChecklist(1, ITEMS);
    }

    private void assertRejected(String state, String query) {
        var error = assertThrows(SQLException.class, () -> db.transaction(connection -> {
            try (var sql = connection.createStatement()) {
                return sql.executeUpdate(query);
            }
        }));
        assertEquals(state, error.getSQLState());
    }

    private static String scalar(Connection connection, String query) throws SQLException {
        try (var sql = connection.createStatement(); var rows = sql.executeQuery(query)) {
            assertTrue(rows.next());
            return rows.getString(1);
        }
    }
}
