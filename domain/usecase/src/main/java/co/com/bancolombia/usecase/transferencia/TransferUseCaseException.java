package co.com.bancolombia.usecase.transferencia;

public class TransferUseCaseException extends RuntimeException {
    private final String code;
    private final String field;

    public TransferUseCaseException(String code, String field, String message) {
        super(message);
        this.code = code;
        this.field = field;
    }

    public String getCode() {
        return code;
    }

    public String getField() {
        return field;
    }
}
