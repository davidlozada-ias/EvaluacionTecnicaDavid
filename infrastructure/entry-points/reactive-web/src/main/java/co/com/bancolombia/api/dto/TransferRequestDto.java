package co.com.bancolombia.api.dto;

import co.com.bancolombia.model.transferencia.TransferCommand;
import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Datos requeridos para simular o aplicar una transferencia")
public record TransferRequestDto(
        @Schema(description = "Identificador de la cuenta origen", example = "C-001", requiredMode = Schema.RequiredMode.REQUIRED)
        String cuentaOrigenId,
        @Schema(description = "Número de cuenta destino de 10 dígitos", example = "4098761234", requiredMode = Schema.RequiredMode.REQUIRED)
        String numeroCuentaDestino,
        @Schema(description = "Monto en pesos colombianos", minimum = "1000", maximum = "50000000", example = "150000", requiredMode = Schema.RequiredMode.REQUIRED)
        long monto,
        @Schema(description = "Descripción opcional de hasta 60 caracteres", example = "Arriendo")
        String descripcion,
        @Schema(description = "true calcula el GMF sin aplicar el movimiento", example = "false")
        boolean simular) {
    public TransferCommand toCommand() {
        return new TransferCommand(cuentaOrigenId, numeroCuentaDestino, monto, descripcion, simular);
    }
}
