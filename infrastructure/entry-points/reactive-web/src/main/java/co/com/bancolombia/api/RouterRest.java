package co.com.bancolombia.api;

import co.com.bancolombia.api.dto.ApiErrorResponseDto;
import co.com.bancolombia.api.dto.TransferHistoryResponseDto;
import co.com.bancolombia.api.dto.TransferPreviewResponseDto;
import co.com.bancolombia.api.dto.TransferReceiptResponseDto;
import co.com.bancolombia.api.dto.TransferRequestDto;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.enums.ParameterIn;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import org.springdoc.core.annotations.RouterOperation;
import org.springdoc.core.annotations.RouterOperations;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.reactive.function.server.RouterFunction;
import org.springframework.web.reactive.function.server.ServerResponse;

import static org.springframework.web.reactive.function.server.RequestPredicates.*;
import static org.springframework.web.reactive.function.server.RouterFunctions.route;

@Configuration
public class RouterRest {

    private static final String TRANSFER_PATH = "/api/v1/transferencias";
    private static final String HISTORY_PATH = "/api/v1/cuentas/{cuentaId}/transferencias";

    @Bean
    @RouterOperations({
            @RouterOperation(
                    path = TRANSFER_PATH,
                    method = RequestMethod.POST,
                    beanClass = Handler.class,
                    beanMethod = "transfer",
                    operation = @Operation(
                            operationId = "createTransfer",
                            summary = "Simular o aplicar una transferencia entre cuentas del banco",
                            parameters = {
                                    @Parameter(name = "X-Cliente-Id", in = ParameterIn.HEADER, required = true),
                                    @Parameter(name = "Idempotency-Key", in = ParameterIn.HEADER, required = true)
                            },
                            requestBody = @io.swagger.v3.oas.annotations.parameters.RequestBody(
                                    required = true,
                                    content = @Content(schema = @Schema(implementation = TransferRequestDto.class))),
                            responses = {
                                    @ApiResponse(responseCode = "200", description = "Simulación calculada",
                                            content = @Content(schema = @Schema(implementation = TransferPreviewResponseDto.class))),
                                    @ApiResponse(responseCode = "201", description = "Transferencia aplicada",
                                            content = @Content(schema = @Schema(implementation = TransferReceiptResponseDto.class))),
                                    @ApiResponse(responseCode = "403", description = "Cuenta origen no autorizada",
                                            content = @Content(schema = @Schema(implementation = ApiErrorResponseDto.class))),
                                    @ApiResponse(responseCode = "409", description = "Clave de idempotencia reutilizada",
                                            content = @Content(schema = @Schema(implementation = ApiErrorResponseDto.class))),
                                    @ApiResponse(responseCode = "422", description = "Regla de negocio incumplida",
                                            content = @Content(schema = @Schema(implementation = ApiErrorResponseDto.class)))
                            })),
            @RouterOperation(
                    path = HISTORY_PATH,
                    method = RequestMethod.GET,
                    beanClass = Handler.class,
                    beanMethod = "history",
                    operation = @Operation(
                            operationId = "getAccountTransferHistory",
                            summary = "Consultar el historial descendente de una cuenta",
                            parameters = {
                                    @Parameter(name = "cuentaId", in = ParameterIn.PATH, required = true),
                                    @Parameter(name = "X-Cliente-Id", in = ParameterIn.HEADER, required = true),
                                    @Parameter(name = "limite", in = ParameterIn.QUERY, description = "Entre 1 y 50; por defecto 20"),
                                    @Parameter(name = "cursor", in = ParameterIn.QUERY, description = "Cursor opaco de la página anterior")
                            },
                            responses = {
                                    @ApiResponse(responseCode = "200", description = "Página de historial",
                                            content = @Content(schema = @Schema(implementation = TransferHistoryResponseDto.class))),
                                    @ApiResponse(responseCode = "403", description = "Cuenta no autorizada",
                                            content = @Content(schema = @Schema(implementation = ApiErrorResponseDto.class)))
                            }))
    })
    public RouterFunction<ServerResponse> routerFunction(Handler handler) {
        return route(POST(TRANSFER_PATH), handler::transfer)
                .andRoute(GET(HISTORY_PATH), handler::history);
    }
}