package co.com.bancolombia.api.dto;

import co.com.bancolombia.model.transferencia.TransferReceipt;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.OffsetDateTime;

@Schema(description = "Comprobante de una transferencia aplicada")
public record TransferReceiptResponseDto(String id, String estado, long monto, long gmf,
                                         long debitoTotal, OffsetDateTime fecha) {
    public static TransferReceiptResponseDto from(TransferReceipt receipt) {
        return new TransferReceiptResponseDto(receipt.id(), receipt.estado(), receipt.monto(),
                receipt.gmf(), receipt.debitoTotal(), receipt.fecha());
    }
}
