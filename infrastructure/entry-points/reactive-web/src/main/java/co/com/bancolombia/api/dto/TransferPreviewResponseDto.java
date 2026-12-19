package co.com.bancolombia.api.dto;

import co.com.bancolombia.model.transferencia.TransferPreview;
import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Resultado de simulación, sin modificar saldos")
public record TransferPreviewResponseDto(long monto, long gmf, long debitoTotal) {
    public static TransferPreviewResponseDto from(TransferPreview preview) {
        return new TransferPreviewResponseDto(preview.monto(), preview.gmf(), preview.debitoTotal());
    }
}
