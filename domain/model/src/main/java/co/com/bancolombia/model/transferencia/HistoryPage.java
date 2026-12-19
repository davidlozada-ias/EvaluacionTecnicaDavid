package co.com.bancolombia.model.transferencia;

import java.util.List;

public record HistoryPage(List<HistoryItem> items, String siguienteCursor) {
}
