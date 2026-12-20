package bridge360.application.port;

public final class StorageException extends RuntimeException {
    private static final long serialVersionUID = 1L;

    public StorageException(Throwable cause) {
        super("Database operation failed", cause);
    }
}
