package academy.dealradar.provider;

import java.io.IOException;

public class ProviderHttpException extends IOException {

    private static final int TOO_MANY_REQUESTS = 429;
    private static final int INTERNAL_SERVER_ERROR = 500;

    private final int statusCode;

    public ProviderHttpException(int statusCode) {
        this(statusCode, "Ошибка HTTP: " + statusCode);
    }

    public ProviderHttpException(int statusCode, String message) {
        super(message);
        this.statusCode = statusCode;
    }

    public int statusCode() {
        return statusCode;
    }

    public boolean isRetryable() {
        return statusCode == TOO_MANY_REQUESTS || statusCode >= INTERNAL_SERVER_ERROR;
    }
}
