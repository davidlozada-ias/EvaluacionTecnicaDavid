package co.com.bancolombia.api;

import co.com.bancolombia.api.constants.ResponseCodes;
import co.com.bancolombia.api.dto.ApiErrorResponseDto;
import co.com.bancolombia.api.dto.TransferHistoryResponseDto;
import co.com.bancolombia.api.dto.TransferPreviewResponseDto;
import co.com.bancolombia.api.dto.TransferReceiptResponseDto;
import co.com.bancolombia.api.dto.TransferRequestDto;
import co.com.bancolombia.api.exception.ApiException;
import co.com.bancolombia.model.transferencia.TransferPreview;
import co.com.bancolombia.model.transferencia.TransferReceipt;
import co.com.bancolombia.model.transferencia.TransferResult;
import co.com.bancolombia.model.transferencia.TransferConstants;
import co.com.bancolombia.usecase.transferencia.TransferUseCase;
import co.com.bancolombia.usecase.transferencia.TransferUseCaseException;
import lombok.RequiredArgsConstructor;
import org.springframework.core.codec.DecodingException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.reactive.function.server.ServerRequest;
import org.springframework.web.reactive.function.server.ServerResponse;
import reactor.core.publisher.Mono;

@Component
@RequiredArgsConstructor
public class Handler {
    private static final Logger LOGGER = LoggerFactory.getLogger(Handler.class);
    private final TransferUseCase transferUseCase;

    public Mono<ServerResponse> transfer(ServerRequest request) {
        String customerId = request.headers().firstHeader("X-Cliente-Id");
        String idempotencyKey = request.headers().firstHeader("Idempotency-Key");
        return request.bodyToMono(TransferRequestDto.class)
                .switchIfEmpty(Mono.error(new ApiException(ResponseCodes.CUERPO_INVALIDO)))
                .flatMap(dto -> transferUseCase.transfer(dto.toCommand(), customerId, idempotencyKey))
                .flatMap(result -> transferResponse(result))
                .onErrorResume(this::errorResponse);
    }

    public Mono<ServerResponse> history(ServerRequest request) {
        String customerId = request.headers().firstHeader("X-Cliente-Id");
        int limit;
        try {
            limit = request.queryParam("limite")
                    .map(Integer::parseInt).orElse(TransferConstants.DEFAULT_HISTORY_LIMIT);
        } catch (NumberFormatException exception) {
            return errorResponse(new ApiException(ResponseCodes.LIMITE_INVALIDO));
        }
        return transferUseCase.history(request.pathVariable("cuentaId"), customerId, limit,
                        request.queryParam("cursor").orElse(null))
                .map(TransferHistoryResponseDto::from)
                .doOnNext(page -> LOGGER.info("Transfer history served itemCount={} hasNext={}",
                        page.items().size(), page.siguienteCursor() != null))
                .flatMap(response -> ServerResponse.ok().bodyValue(response))
                .onErrorResume(this::errorResponse);
    }

    private Mono<ServerResponse> transferResponse(TransferResult result) {
        if (result instanceof TransferPreview preview) {
            LOGGER.info("Transfer simulation completed");
            return ServerResponse.ok().bodyValue(TransferPreviewResponseDto.from(preview));
        }
        if (result instanceof TransferReceipt receipt) {
            LOGGER.info("Transfer applied reference={}", receipt.id());
            return ServerResponse.status(HttpStatus.CREATED).bodyValue(TransferReceiptResponseDto.from(receipt));
        }
        return Mono.error(new IllegalStateException("Unsupported transfer response type"));
    }

    private Mono<ServerResponse> errorResponse(Throwable error) {
        if (error instanceof DecodingException) {
            return errorResponse(new ApiException(ResponseCodes.CUERPO_INVALIDO));
        }
        if (error instanceof TransferUseCaseException useCaseException) {
            return errorResponse(new ApiException(ResponseCodes.fromCode(useCaseException.getCode()),
                    useCaseException.getField(), useCaseException.getMessage()));
        }
        if (error instanceof ApiException apiException) {
            LOGGER.warn("API request rejected code={}", apiException.getResponseCode().getCode());
            return ServerResponse.status(apiException.getResponseCode().getStatus())
                    .bodyValue(new ApiErrorResponseDto(apiException.getResponseCode().getCode(),
                            apiException.getField() == null ? "" : apiException.getField(),
                            apiException.getMessage()));
        }
        LOGGER.error("Unhandled API error type={}", error.getClass().getSimpleName());
        return ServerResponse.status(HttpStatus.INTERNAL_SERVER_ERROR)
                .bodyValue(new ApiErrorResponseDto(ResponseCodes.ERROR_INTERNO.getCode(), "",
                        ResponseCodes.ERROR_INTERNO.getMessage()));
    }
}
