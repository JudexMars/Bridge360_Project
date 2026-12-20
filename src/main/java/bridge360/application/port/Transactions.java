package bridge360.application.port;

import java.util.function.Function;

public interface Transactions {
    boolean isReady();

    /** Commit only when the operation, including result preparation, returns successfully. */
    <T> T execute(Function<Repositories, T> operation);
}
