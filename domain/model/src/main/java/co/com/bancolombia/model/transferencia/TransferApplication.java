package co.com.bancolombia.model.transferencia;

public record TransferApplication(Transfer transfer, long totalDebit, long exemptIncrease, String exemptionMonth) {
}
