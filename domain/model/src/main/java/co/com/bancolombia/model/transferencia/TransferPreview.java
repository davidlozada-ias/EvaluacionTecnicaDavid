package co.com.bancolombia.model.transferencia;

public record TransferPreview(long monto, long gmf, long debitoTotal) implements TransferResult {
}
