package co.com.bancolombia.r2dbc.transferencia;

import co.com.bancolombia.model.cuenta.Account;
import co.com.bancolombia.model.transferencia.HistoryCursor;
import co.com.bancolombia.model.transferencia.IdempotencyRecord;
import co.com.bancolombia.model.transferencia.LockedAccounts;
import co.com.bancolombia.model.transferencia.Transfer;
import co.com.bancolombia.model.transferencia.TransferApplication;
import co.com.bancolombia.model.transferencia.TransferCommand;
import co.com.bancolombia.model.transferencia.gateways.TransferRepository;
import org.springframework.r2dbc.core.DatabaseClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.reactive.TransactionalOperator;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import reactor.core.publisher.Mono;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;

@Repository
public class TransferRepositoryAdapter implements TransferRepository {
    private static final DateTimeFormatter HISTORY_KEY_DATE = DateTimeFormatter.ofPattern("yyyyMMddHHmmssSSSSSS");
    private static final Logger LOGGER = LoggerFactory.getLogger(TransferRepositoryAdapter.class);

    private final DatabaseClient database;
    private final TransactionalOperator transactions;

    public TransferRepositoryAdapter(DatabaseClient database, TransactionalOperator transactions) {
        this.database = database;
        this.transactions = transactions;
    }

    @Override
    public Mono<Account> findAccountById(String accountId) {
        return database.sql("SELECT id, cliente_id, numero, tipo, estado, saldo, exenta_gmf, " +
                        "usado_exento_mes, mes_exento FROM cuentas WHERE id = :id")
                .bind("id", accountId).map((row, metadata) -> account(
                        row.get("id", String.class), row.get("cliente_id", String.class), row.get("numero", String.class),
                        row.get("tipo", String.class), row.get("estado", String.class), row.get("saldo", Long.class),
                        row.get("exenta_gmf", Boolean.class), row.get("usado_exento_mes", Long.class),
                        row.get("mes_exento", String.class))).one();
    }

    @Override
    public Mono<Account> findAccountByNumber(String accountNumber) {
        return database.sql("SELECT id, cliente_id, numero, tipo, estado, saldo, exenta_gmf, " +
                        "usado_exento_mes, mes_exento FROM cuentas WHERE numero = :number")
                .bind("number", accountNumber).map((row, metadata) -> account(
                        row.get("id", String.class), row.get("cliente_id", String.class), row.get("numero", String.class),
                        row.get("tipo", String.class), row.get("estado", String.class), row.get("saldo", Long.class),
                        row.get("exenta_gmf", Boolean.class), row.get("usado_exento_mes", Long.class),
                        row.get("mes_exento", String.class))).one();
    }

    @Override
    public Mono<IdempotencyRecord> findIdempotency(String key) {
        return database.sql("SELECT hash_solicitud, respuesta_id, respuesta_fecha, respuesta_monto, " +
                        "respuesta_gmf, respuesta_total FROM idempotencia WHERE clave = :key")
                .bind("key", key).map((row, metadata) -> {
                    return new IdempotencyRecord(row.get("hash_solicitud", String.class),
                            row.get("respuesta_id", String.class), row.get("respuesta_monto", Long.class),
                            row.get("respuesta_gmf", Long.class), row.get("respuesta_fecha", LocalDateTime.class),
                            row.get("respuesta_total", Long.class));
                }).one();
    }

    @Override
    public Mono<TransferApplication> applyAtomically(String key, String requestHash, TransferCommand command,
                                                       Function<LockedAccounts, TransferApplication> createApplication) {
        return lockAccounts(command.cuentaOrigenId(), command.numeroCuentaDestino())
                .flatMap(accounts -> {
                    if (accounts.size() != 2)
                        return Mono.error(new IllegalStateException("Origin and destination accounts must exist"));
                    Account origin = accounts.stream()
                            .filter(account -> command.cuentaOrigenId().equals(account.id())).findFirst().orElseThrow();
                    Account destination = accounts.stream()
                            .filter(account -> command.numeroCuentaDestino().equals(account.number())).findFirst().orElseThrow();
                    return findIdempotency(key)
                            .flatMap(existing -> Mono.<TransferApplication>error(new IdempotencyKeyAlreadyExistsException()))
                            .switchIfEmpty(Mono.defer(() -> reserveIdempotency(key, requestHash)
                                    .then(Mono.fromSupplier(() ->
                                            createApplication.apply(new LockedAccounts(origin, destination))))
                                    .flatMap(application -> persistApplication(key, application)
                                            .thenReturn(application))));
                }).as(transactions::transactional)
                .doOnSuccess(application -> LOGGER.info("Transfer persisted reference={}", application.transfer().id()));
    }

    @Override
    public Mono<List<Transfer>> findHistory(String accountId, HistoryCursor cursor, int limit) {
        return Mono.zip(historyRows(accountId, cursor, limit, true),
                        historyRows(accountId, cursor, limit, false))
                .map(results -> {
                    List<Transfer> rows = new ArrayList<>(results.getT1());
                    rows.addAll(results.getT2());
                    rows.sort(Comparator.comparing(Transfer::date).reversed()
                            .thenComparing(Transfer::id, Comparator.reverseOrder()));
                    return rows.size() > limit ? new ArrayList<>(rows.subList(0, limit)) : rows;
                })
                .doOnError(error -> LOGGER.error("Transfer history query failed type={}",
                        error.getClass().getSimpleName()));
    }

    @Override
    public Mono<Map<String, String>> findAccountNumbers(Set<String> accountIds) {
        if (accountIds.isEmpty()) return Mono.just(Map.of());
        StringBuilder sql = new StringBuilder("SELECT id, numero FROM cuentas WHERE id IN (");
        int index = 0;
        for (String ignored : accountIds) {
            if (index > 0) sql.append(", ");
            sql.append(":account").append(index++);
        }
        sql.append(')');
        DatabaseClient.GenericExecuteSpec query = database.sql(sql.toString());
        index = 0;
        for (String accountId : accountIds) query = query.bind("account" + index++, accountId);
        return query.map((row, metadata) -> Map.entry(row.get("id", String.class), row.get("numero", String.class)))
                .all().collectMap(Map.Entry::getKey, Map.Entry::getValue);
    }

    private Mono<List<Account>> lockAccounts(String originId, String destinationNumber) {
        return database.sql("SELECT id, cliente_id, numero, tipo, estado, saldo, exenta_gmf, " +
                        "usado_exento_mes, mes_exento FROM cuentas " +
                        "WHERE id = :origin OR numero = :destination ORDER BY id FOR UPDATE")
                .bind("origin", originId).bind("destination", destinationNumber)
                .map((row, metadata) -> account(
                        row.get("id", String.class), row.get("cliente_id", String.class), row.get("numero", String.class),
                        row.get("tipo", String.class), row.get("estado", String.class), row.get("saldo", Long.class),
                        row.get("exenta_gmf", Boolean.class), row.get("usado_exento_mes", Long.class),
                        row.get("mes_exento", String.class))).all().collectList();
    }

    private Mono<Long> reserveIdempotency(String key, String requestHash) {
        return database.sql("INSERT INTO idempotencia (clave, hash_solicitud, creado_en) " +
                        "VALUES (:key, :hash, :createdAt)")
                .bind("key", key).bind("hash", requestHash).bind("createdAt", LocalDateTime.now())
                .fetch().rowsUpdated();
    }

    private Mono<Void> persistApplication(String key, TransferApplication application) {
        Transfer transfer = application.transfer();
        String historyKey = historyKey(transfer.date(), transfer.id());
        return database.sql("UPDATE cuentas SET saldo = saldo - :debit, " +
                        "usado_exento_mes = CASE WHEN mes_exento = :month THEN usado_exento_mes + :exempt " +
                        "ELSE :exempt END, mes_exento = :month WHERE id = :id AND saldo >= :debit")
                .bind("debit", application.totalDebit()).bind("exempt", application.exemptIncrease())
                .bind("month", application.exemptionMonth()).bind("id", transfer.originId())
                .fetch().rowsUpdated()
                .flatMap(updated -> updated == 0
                        ? Mono.error(new IllegalStateException("Origin balance changed during transfer"))
                        : database.sql("UPDATE cuentas SET saldo = saldo + :amount WHERE id = :id AND estado = 'activa'")
                        .bind("amount", transfer.amount()).bind("id", transfer.destinationId()).fetch().rowsUpdated())
                .flatMap(updated -> updated == 0
                        ? Mono.error(new IllegalStateException("Destination account is not active"))
                        : insertTransfer(transfer, historyKey))
                .flatMap(updated -> database.sql("UPDATE idempotencia SET respuesta_id = :id, respuesta_fecha = :date, " +
                                "respuesta_monto = :amount, respuesta_gmf = :gmf, respuesta_total = :total WHERE clave = :key")
                        .bind("id", transfer.id()).bind("date", transfer.date()).bind("amount", transfer.amount())
                        .bind("gmf", transfer.gmf()).bind("total", application.totalDebit()).bind("key", key)
                        .fetch().rowsUpdated())
                .then()
                .doOnError(error -> LOGGER.error("Transfer persistence failed type={}",
                        error.getClass().getSimpleName()));
    }

    private Mono<Long> insertTransfer(Transfer transfer, String historyKey) {
        DatabaseClient.GenericExecuteSpec insert = database.sql("INSERT INTO transferencias (id, origen_id, destino_id, " +
                        "monto, gmf, descripcion, fecha, estado, history_key) " +
                        "VALUES (:id, :origin, :destination, :amount, :gmf, :description, :date, :status, :historyKey)")
                .bind("id", transfer.id()).bind("origin", transfer.originId())
                .bind("destination", transfer.destinationId()).bind("amount", transfer.amount())
                .bind("gmf", transfer.gmf()).bind("date", transfer.date()).bind("status", transfer.status())
                .bind("historyKey", historyKey);
        if (transfer.description() == null) insert = insert.bindNull("description", String.class);
        else insert = insert.bind("description", transfer.description());
        return insert.fetch().rowsUpdated();
    }

    private Mono<List<Transfer>> historyRows(String accountId, HistoryCursor cursor, int limit, boolean outgoing) {
        String predicate = outgoing ? "t.origen_id = :account"
                : "t.destino_id = :account AND t.origen_id <> :account";
        String sql = "SELECT t.id, t.origen_id, t.destino_id, t.monto, t.gmf, t.descripcion, t.fecha, t.estado " +
                "FROM transferencias t WHERE " + predicate +
                (cursor == null ? "" : " AND t.history_key < :cursorKey") +
                " ORDER BY t.history_key DESC LIMIT :limit";
        DatabaseClient.GenericExecuteSpec query = database.sql(sql).bind("account", accountId).bind("limit", limit);
        if (cursor != null) query = query.bind("cursorKey", historyKey(cursor.date(), cursor.id()));
        return query.map((row, metadata) -> new Transfer(
                row.get("id", String.class), row.get("origen_id", String.class), row.get("destino_id", String.class),
                row.get("monto", Long.class), row.get("gmf", Long.class), row.get("descripcion", String.class),
                row.get("fecha", LocalDateTime.class), row.get("estado", String.class))).all().collectList();
    }

    private Account account(String id, String customerId, String number, String type, String status, Long balance,
                            Boolean exempt, Long exemptUsed, String exemptMonth) {
        return new Account(id, customerId, number, type, status, balance,
                Boolean.TRUE.equals(exempt), exemptUsed, exemptMonth);
    }

    private String historyKey(LocalDateTime date, String id) {
        return date.format(HISTORY_KEY_DATE) + "|" + id;
    }

    private static final class IdempotencyKeyAlreadyExistsException extends RuntimeException {
    }
}
