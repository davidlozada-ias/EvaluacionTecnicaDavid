package co.com.bancolombia.model.transferencia;

public sealed interface TransferResult permits TransferPreview, TransferReceipt {
}
