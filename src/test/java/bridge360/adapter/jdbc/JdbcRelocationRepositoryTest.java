package bridge360.adapter.jdbc;

import bridge360.application.port.StorageException;
import bridge360.domain.ChecklistItem;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.sql.DriverManager;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class JdbcRelocationRepositoryTest {
    @Test
    void checklistParticipatesInOfferTransactionAndCompletionIsIdempotent() throws Exception {
        try (var connection = DriverManager.getConnection("jdbc:h2:mem:");
             var statement = connection.createStatement();
             var schema = getClass().getResourceAsStream("/db/relocation.sql")) {
            assertNotNull(schema, "Missing /db/relocation.sql");
            statement.execute("CREATE TABLE applications (id BIGINT PRIMARY KEY)");
            statement.execute(new String(schema.readAllBytes(), StandardCharsets.UTF_8));
            statement.execute("INSERT INTO applications VALUES (1)");
            var names = List.of("виза", "жильё", "первичное обустройство", "разрешение на работу");
            var relocation = new JdbcRelocationRepository(new Jdbc(connection));
            assertThrows(StorageException.class, () -> relocation.createChecklist(1, names));
            connection.setAutoCommit(false);
            relocation.createChecklist(1, names);
            connection.rollback();
            assertTrue(relocation.findItems(1).isEmpty());

            relocation.createChecklist(1, names);
            connection.commit();
            assertThrows(StorageException.class, () -> relocation.createChecklist(1, names));
            connection.rollback();
            assertEquals(names.stream().map(name -> new ChecklistItem(1, name, false)).toList(),
                    relocation.findItems(1));
            assertTrue(relocation.markCompleted(1, "виза"));
            assertTrue(relocation.markCompleted(1, "виза"));
            assertFalse(relocation.markCompleted(1, "неизвестный пункт"));
            assertEquals(List.of(new ChecklistItem(1, "виза", true)),
                    relocation.findItems(1).stream().filter(ChecklistItem::completed).toList());
        }
    }
}
