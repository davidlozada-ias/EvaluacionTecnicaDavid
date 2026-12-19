package co.com.bancolombia.model.transferencia;

import java.time.ZoneId;

public final class TransferConstants {
    public static final long EXEMPT_MONTHLY_CAP = 18_000_000L;
    public static final long MIN_AMOUNT = 1_000L;
    public static final long MAX_AMOUNT = 50_000_000L;
    public static final int DEFAULT_HISTORY_LIMIT = 20;
    public static final int MAX_HISTORY_LIMIT = 50;
    public static final ZoneId COLOMBIA_ZONE = ZoneId.of("America/Bogota");

    private TransferConstants() {
    }
}
