package co.com.bancolombia.model.transferencia;

public record TransferCommand(String cuentaOrigenId, String numeroCuentaDestino, long monto,
                              String descripcion, boolean simular) {
}
