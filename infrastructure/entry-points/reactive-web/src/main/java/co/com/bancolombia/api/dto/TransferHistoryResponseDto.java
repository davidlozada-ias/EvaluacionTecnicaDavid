package co.com.bancolombia.api.dto;

import co.com.bancolombia.model.transferencia.HistoryPage;
import io.swagger.v3.oas.annotations.media.Schema;

import java.util.List;

@Schema(description = "Página del historial de transferencias")
public record TransferHistoryResponseDto(List<TransferHistoryItemDto> items, String siguienteCursor) {
    public static TransferHistoryResponseDto from(HistoryPage page) {
        return new TransferHistoryResponseDto(
                page.items().stream().map(TransferHistoryItemDto::from).toList(), page.siguienteCursor());
    }
}
