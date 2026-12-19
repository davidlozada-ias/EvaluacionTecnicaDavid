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
    CUERPO_INVALIDO("CUERPO_INVALIDO", "El cuerpo de la solicitud no es válido", HttpStatus.BAD_REQUEST),
    CLAVE_INVALIDA("CLAVE_INVALIDA", "Idempotency-Key UUID obligatorio", HttpStatus.BAD_REQUEST),
    LIMITE_INVALIDO("LIMITE_INVALIDO", "El límite debe ser un entero entre 1 y 50", HttpStatus.BAD_REQUEST),
    CURSOR_INVALIDO("CURSOR_INVALIDO", "Cursor inválido", HttpStatus.BAD_REQUEST),
    ACCESO_DENEGADO("ACCESO_DENEGADO", "Cuenta no autorizada", HttpStatus.FORBIDDEN),
    CLAVE_REUTILIZADA("CLAVE_REUTILIZADA", "La clave ya se usó con otro cuerpo", HttpStatus.CONFLICT),
    MONTO_INVALIDO("MONTO_INVALIDO", "El monto debe estar entre 1.000 y 50.000.000 pesos", HttpStatus.UNPROCESSABLE_ENTITY),
    DESCRIPCION_INVALIDA("DESCRIPCION_INVALIDA", "La descripción no cumple el formato permitido", HttpStatus.UNPROCESSABLE_ENTITY),
    CUENTA_DESTINO_INEXISTENTE("CUENTA_DESTINO_INEXISTENTE", "La cuenta destino no existe", HttpStatus.UNPROCESSABLE_ENTITY),
    CUENTA_NO_ACTIVA("CUENTA_NO_ACTIVA", "La cuenta debe estar activa", HttpStatus.UNPROCESSABLE_ENTITY),
    MISMA_CUENTA("MISMA_CUENTA", "Origen y destino deben ser distintos", HttpStatus.UNPROCESSABLE_ENTITY),
    SALDO_INSUFICIENTE("SALDO_INSUFICIENTE", "Saldo insuficiente", HttpStatus.UNPROCESSABLE_ENTITY),
    ERROR_INTERNO("ERROR_INTERNO", "No fue posible procesar la solicitud", HttpStatus.INTERNAL_SERVER_ERROR);

    private final String code;
    private final String message;
    private final HttpStatus status;

    public static ResponseCodes fromCode(String code) {
        for (ResponseCodes responseCode : values()) {
            if (responseCode.code.equals(code)) return responseCode;
        }
        return ERROR_INTERNO;
    }
}