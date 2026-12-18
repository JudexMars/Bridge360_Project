package bridge360.relocation;

import java.sql.Connection;
import java.sql.SQLException;

public interface ChecklistCreator {
    /**
     * Inserts four unchecked items in the caller's offer confirmation transaction.
     * The caller owns commit, rollback and close. Propagate failures to the caller.
     */
    void createChecklist(Connection connection, long applicationId) throws SQLException;
}
