package co.com.bancolombia.api.dto;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Error de validación o negocio")
public record ApiErrorResponseDto(String codigo, String campo, String mensaje) {
}
