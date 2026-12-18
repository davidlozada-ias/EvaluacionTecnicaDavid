package co.com.bancolombia.api.constants;

import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;

@Getter
@RequiredArgsConstructor
public enum ResponseCodes {

    CLIENTE_CREADO("CLI-001", "Cliente creado correctamente", HttpStatus.CREATED),
    CLIENTES_LISTADOS("CLI-002", "Clientes consultados correctamente", HttpStatus.OK),
    CLIENTE_CONSULTADO("CLI-003", "Cliente consultado correctamente", HttpStatus.OK),
    CLIENTE_ELIMINADO("CLI-004", "Cliente eliminado correctamente", HttpStatus.OK),
    CLIENTE_NO_ENCONTRADO("CLI-404", "Cliente no encontrado", HttpStatus.NOT_FOUND),
    VALIDACION_ERROR("CLI-400", "Los datos proporcionados no son válidos", HttpStatus.BAD_REQUEST),
    CUERPO_OBLIGATORIO("CLI-401", "El cuerpo de la solicitud es obligatorio", HttpStatus.BAD_REQUEST),
    ID_INVALIDO("CLI-402", "El ID debe ser un número mayor que cero", HttpStatus.BAD_REQUEST),
    ERROR_INTERNO("GEN-500", "Ocurrió un error interno", HttpStatus.INTERNAL_SERVER_ERROR);

    private final String code;
    private final String message;
    private final HttpStatus status;
}