package bridge360.domain;

/** Rejection of a business operation. Only the HTTP adapter assigns a status code. */
public final class BusinessException extends RuntimeException {
    private static final long serialVersionUID = 1L;

    public enum Kind { INVALID, FORBIDDEN, NOT_FOUND, CONFLICT }

    private final Kind kind;

    public BusinessException(Kind kind, String message) {
        super(message);
        this.kind = kind;
    }

    public Kind kind() {
        return kind;
    }
}
