package co.com.bancolombia.api.exception;

import co.com.bancolombia.api.constants.ResponseCodes;
import lombok.Getter;

@Getter
public class ApiException extends RuntimeException {

    private final ResponseCodes responseCode;
    private final String field;

    public ApiException(ResponseCodes responseCode) {
        this(responseCode, null, responseCode.getMessage());
    }

    public ApiException(ResponseCodes responseCode, String field, String message) {
        super(message);
        this.responseCode = responseCode;
        this.field = field;
    }
}
