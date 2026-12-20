package bridge360.application.port;

import java.io.Serial;

public final class StorageException extends RuntimeException {
    @Serial
    private static final long serialVersionUID = 1L;

    public StorageException(Throwable cause) {
        super("Database operation failed", cause);
    }
}
