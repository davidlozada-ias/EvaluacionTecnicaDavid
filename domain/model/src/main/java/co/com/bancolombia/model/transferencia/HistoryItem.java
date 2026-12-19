package co.com.bancolombia.model.transferencia;

import java.time.LocalDateTime;

public record HistoryItem(String id, LocalDateTime date, String counterpartyAccountNumber, long amount,
                          long gmf, String description, String status) {
}
