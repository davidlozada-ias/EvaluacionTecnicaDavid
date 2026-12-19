package co.com.bancolombia.model.transferencia;

import java.time.LocalDateTime;

public record Transfer(String id, String originId, String destinationId, long amount, long gmf,
                       String description, LocalDateTime date, String status) {
}
