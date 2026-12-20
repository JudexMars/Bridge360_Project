package bridge360.adapter.http;

import bridge360.application.port.StorageException;
import bridge360.domain.BusinessException;

final class HttpErrorHandler {
    private static final System.Logger LOG = System.getLogger(HttpErrorHandler.class.getName());

    private HttpErrorHandler() {}

    static HttpResponseWriter.Encoded handle(RuntimeException failure) {
        if (failure instanceof ApiException api) {
            return HttpResponseWriter.error(api.status(), api.getMessage());
        }
        if (failure instanceof BusinessException business) {
            int status = switch (business.kind()) {
                case INVALID -> 400;
                case FORBIDDEN -> 403;
                case NOT_FOUND -> 404;
                case CONFLICT -> 409;
            };
            return HttpResponseWriter.error(status, business.getMessage());
        }
        if (failure instanceof StorageException) {
            LOG.log(System.Logger.Level.ERROR, "Database operation failed");
            return HttpResponseWriter.error(500, "Database operation failed");
        }
        LOG.log(System.Logger.Level.ERROR, "Request failed", failure);
        return HttpResponseWriter.error(500, "Internal server error");
    }
}
