package co.com.bancolombia.api.dto;


import co.com.bancolombia.api.constants.ResponseCodes;

import java.time.Instant;

public record ApiResponse<T>(
        boolean success,
        String code,
        String message,
        T data,
        Instant timestamp
) {

    public static <T> ApiResponse<T> success(
            ResponseCodes responseCode,
            T data) {

        return new ApiResponse<>(
                true,
                responseCode.getCode(),
                responseCode.getMessage(),
                data,
                Instant.now()
        );
    }

    public static ApiResponse<Void> error(
            ResponseCodes responseCode) {

        return new ApiResponse<>(
                false,
                responseCode.getCode(),
                responseCode.getMessage(),
                null,
                Instant.now()
        );
    }
}