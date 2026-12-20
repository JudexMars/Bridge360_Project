package bridge360.adapter.http;

import bridge360.application.port.StorageException;
import bridge360.domain.BusinessException;

import static bridge360.adapter.http.HttpResponseWriter.*;

final class HttpErrorHandler {
    private static final System.Logger LOG = System.getLogger(HttpErrorHandler.class.getName());

    private HttpErrorHandler() {}

    static Encoded businessError(BusinessException failure) {
        int status = switch (failure.kind()) {
            case INVALID -> 400;
            case FORBIDDEN -> 403;
            case NOT_FOUND -> 404;
            case CONFLICT -> 409;
        };
        return error(status, failure.getMessage());
    }

    static Encoded storageError(StorageException failure) {
        // Keep SQL parameters and database paths out of both logs and responses.
        LOG.log(System.Logger.Level.ERROR, failure.getMessage());
        return error(500, "Database operation failed");
    }

    static Encoded internalError(RuntimeException failure) {
        LOG.log(System.Logger.Level.ERROR, "Request failed", failure);
        return error(500, "Internal server error");
    }
}
