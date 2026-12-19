package co.com.bancolombia.model.transferencia;

import java.time.OffsetDateTime;

public record TransferReceipt(String id, String estado, long monto, long gmf, long debitoTotal,
                              OffsetDateTime fecha) implements TransferResult {
}
