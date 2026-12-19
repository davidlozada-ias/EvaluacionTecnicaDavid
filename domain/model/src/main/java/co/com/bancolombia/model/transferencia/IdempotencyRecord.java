package co.com.bancolombia.model.transferencia;

import java.time.LocalDateTime;

public record IdempotencyRecord(String requestHash, String transferId, long amount, long gmf,
                                LocalDateTime date, long totalDebit) {
}
