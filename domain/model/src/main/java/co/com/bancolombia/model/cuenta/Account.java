package co.com.bancolombia.model.cuenta;

public record Account(String id, String customerId, String number, String type, String status, long balance,
                      boolean exempt, long exemptUsed, String exemptMonth) {
}
