package co.com.bancolombia.api;

import co.com.bancolombia.api.constants.ResponseCodes;
import co.com.bancolombia.api.dto.ApiResponse;
import co.com.bancolombia.api.exception.ApiException;
import co.com.bancolombia.model.cliente.Cliente;
import co.com.bancolombia.usecase.cliente.ClienteUseCase;
import lombok.RequiredArgsConstructor;
import org.springframework.core.codec.DecodingException;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.server.ServerRequest;
import org.springframework.web.reactive.function.server.ServerResponse;
import reactor.core.publisher.Mono;

@Component
@RequiredArgsConstructor
public class Handler {

    private final ClienteUseCase clienteUseCase;

    // POST /api/v1/clientes
    public Mono<ServerResponse> crearCliente(ServerRequest request) {

        return request.bodyToMono(Cliente.class)
                .switchIfEmpty(Mono.error(
                        new ApiException(ResponseCodes.CUERPO_OBLIGATORIO)
                ))
                .flatMap(clienteUseCase::guardar)
                .flatMap(cliente ->
                        responderExito(
                                ResponseCodes.CLIENTE_CREADO,
                                cliente
                        )
                )
                .onErrorResume(this::manejarError);
    }

    // GET /api/v1/clientes
    public Mono<ServerResponse> listarClientes(ServerRequest request) {

        return clienteUseCase.listarTodos()
                .collectList()
                .flatMap(clientes ->
                        responderExito(
                                ResponseCodes.CLIENTES_LISTADOS,
                                clientes
                        )
                )
                .onErrorResume(this::manejarError);
    }

    // GET /api/v1/clientes/{id}
    public Mono<ServerResponse> buscarCliente(ServerRequest request) {

        return obtenerId(request)
                .flatMap(id ->
                        clienteUseCase.buscarPorId(id)
                                .flatMap(cliente ->
                                        responderExito(
                                                ResponseCodes.CLIENTE_CONSULTADO,
                                                cliente
                                        )
                                )
                                .switchIfEmpty(Mono.defer(() ->
                                        responderError(
                                                ResponseCodes.CLIENTE_NO_ENCONTRADO
                                        )
                                ))
                )
                .onErrorResume(this::manejarError);
    }

    // DELETE /api/v1/clientes/{id}
    public Mono<ServerResponse> eliminarCliente(ServerRequest request) {

        return obtenerId(request)
                .flatMap(id ->
                        clienteUseCase.buscarPorId(id)
                                .flatMap(cliente ->
                                        clienteUseCase.eliminar(id)
                                                .then(Mono.defer(() ->
                                                        responderExito(
                                                                ResponseCodes.CLIENTE_ELIMINADO,
                                                                null
                                                        )
                                                ))
                                )
                                .switchIfEmpty(Mono.defer(() ->
                                        responderError(
                                                ResponseCodes.CLIENTE_NO_ENCONTRADO
                                        )
                                ))
                )
                .onErrorResume(this::manejarError);
    }

    // Validar identificador
    private Mono<Long> obtenerId(ServerRequest request) {

        return Mono.fromCallable(() -> {

            try {
                Long id = Long.valueOf(
                        request.pathVariable("id")
                );

                if (id <= 0) {
                    throw new ApiException(
                            ResponseCodes.ID_INVALIDO
                    );
                }

                return id;

            } catch (NumberFormatException ex) {
                throw new ApiException(
                        ResponseCodes.ID_INVALIDO
                );
            }
        });
    }

    // Respuesta exitosa
    private <T> Mono<ServerResponse> responderExito(
            ResponseCodes responseCode,
            T data) {

        return ServerResponse
                .status(responseCode.getStatus())
                .bodyValue(
                        ApiResponse.success(responseCode, data)
                );
    }

    // Respuesta de error
    private Mono<ServerResponse> responderError(
            ResponseCodes responseCode) {

        return ServerResponse
                .status(responseCode.getStatus())
                .bodyValue(
                        ApiResponse.error(responseCode)
                );
    }

    // Manejo de excepciones
    private Mono<ServerResponse> manejarError(Throwable ex) {

        if (ex instanceof ApiException apiException) {
            return responderError(
                    apiException.getResponseCode()
            );
        }

        if (ex instanceof IllegalArgumentException
                || ex instanceof DecodingException) {

            return responderError(
                    ResponseCodes.VALIDACION_ERROR
            );
        }

        return responderError(
                ResponseCodes.ERROR_INTERNO
        );
    }
}