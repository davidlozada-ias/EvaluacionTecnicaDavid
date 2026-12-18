package co.com.bancolombia.api.exception;

import co.com.bancolombia.api.constants.ResponseCodes;
import lombok.Getter;

@Getter
public class ApiException extends RuntimeException {

    private final ResponseCodes responseCode;

    public ApiException(ResponseCodes responseCode) {
        super(responseCode.getMessage());
        this.responseCode = responseCode;
    }
}
