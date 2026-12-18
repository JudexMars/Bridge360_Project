package bridge360.relocation;

import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;

class JdbcChecklistTest {
    @Test
    void checklistParticipatesInOfferTransactionAndCompletionIsIdempotent() throws Exception {
        var checklist = new JdbcChecklist();
        try (var connection = DriverManager.getConnection("jdbc:h2:mem:");
             var statement = connection.createStatement();
             var schema = getClass().getResourceAsStream("/db/relocation.sql")) {
            statement.execute("CREATE TABLE applications (id BIGINT PRIMARY KEY)");
            statement.execute(new String(schema.readAllBytes(), StandardCharsets.UTF_8));
            statement.execute("INSERT INTO applications VALUES (1)");
            connection.setAutoCommit(false);

            checklist.createChecklist(connection, 1);
            connection.rollback();
            assertEquals(new JdbcChecklist.Summary(List.of(), 0, 0, 0),
                    checklist.getSummary(connection, 1));

            checklist.createChecklist(connection, 1);
            connection.commit();
            assertThrows(SQLException.class, () -> checklist.createChecklist(connection, 1));
            connection.rollback();

            var items = checklist.findItems(connection, 1);
            assertEquals(Set.of("разрешение на работу", "виза", "жильё", "первичное обустройство"),
                    items.stream().map(JdbcChecklist.Item::name).collect(Collectors.toSet()));
            assertTrue(items.stream().noneMatch(JdbcChecklist.Item::completed));
            assertTrue(checklist.completeItem(connection, 1, "виза"));
            assertTrue(checklist.completeItem(connection, 1, "виза"));
            assertFalse(checklist.completeItem(connection, 1, "неизвестный пункт"));
            var summary = checklist.getSummary(connection, 1);
            assertEquals(4, summary.items().size());
            assertEquals(1, summary.completed());
            assertEquals(3, summary.remaining());
            assertEquals(25, summary.completionPercent());
        }
    }
}
