package bridge360.adapter.http;

import java.io.Serial;

/** A client error whose message is safe to return in the JSON response. */
final class ApiException extends RuntimeException {
    @Serial
    private static final long serialVersionUID = 1L;

    private final int status;

    ApiException(int status, String message) {
        super(message);
        this.status = status;
    }

    int status() {
        return status;
    }
}
