package co.com.bancolombia.api.dto;

import co.com.bancolombia.model.transferencia.HistoryItem;
import co.com.bancolombia.model.transferencia.TransferConstants;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.OffsetDateTime;

@Schema(description = "Movimiento de la cuenta con la contraparte enmascarada")
public record TransferHistoryItemDto(String id, OffsetDateTime fecha, String cuentaContraparte, long monto,
                                     long gmf, String descripcion, String estado) {
    public static TransferHistoryItemDto from(HistoryItem item) {
        String number = item.counterpartyAccountNumber();
        String masked = "XXXXXX" + number.substring(number.length() - 4);
        return new TransferHistoryItemDto(item.id(),
                item.date().atZone(TransferConstants.COLOMBIA_ZONE).toOffsetDateTime(), masked, item.amount(),
                item.gmf(), item.description(), item.status());
    }
}
