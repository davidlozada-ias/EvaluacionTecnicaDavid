package co.com.bancolombia.config;

import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.r2dbc.core.DatabaseClient;
import org.springframework.stereotype.Component;

import java.time.Duration;

@Component
@ConditionalOnProperty(name = "test-data.enabled", havingValue = "true")
public class LoadTestDataSeeder implements ApplicationRunner {
    private static final String INSERT_200K = """
            INSERT INTO transferencias (id, origen_id, destino_id, monto, gmf, descripcion, fecha, estado, history_key)
            SELECT 'LOAD-' || CAST(X AS VARCHAR), 'C-005', 'C-003',
                   1000 + MOD(X, 499001),
                   FLOOR(((1000 + MOD(X, 499001)) * 4 + 500) / 1000),
                   'Carga rendimiento',
                   DATEADD('SECOND', -X, TIMESTAMP '2026-11-30 23:59:59'),
                   'APLICADA',
                   FORMATDATETIME(DATEADD('SECOND', -X, TIMESTAMP '2026-11-30 23:59:59'), 'yyyyMMddHHmmssSSSSSS') ||
                   '|LOAD-' || CAST(X AS VARCHAR)
            FROM SYSTEM_RANGE(1, 200000)
            """;

    private final DatabaseClient database;

    public LoadTestDataSeeder(DatabaseClient database) {
        this.database = database;
    }

    @Override
    public void run(ApplicationArguments args) {
        database.sql("DELETE FROM transferencias WHERE id LIKE 'LOAD-%'").fetch().rowsUpdated().block(Duration.ofSeconds(30));
        Long created = database.sql(INSERT_200K).fetch().rowsUpdated().block(Duration.ofMinutes(2));
        if (created == null || created != 200_000L) {
            throw new IllegalStateException("El conjunto de rendimiento requiere 200.000 transferencias");
        }
    }
}
