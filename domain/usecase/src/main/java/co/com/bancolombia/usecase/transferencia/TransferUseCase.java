package co.com.bancolombia.usecase.transferencia;

import co.com.bancolombia.model.cuenta.Account;
import co.com.bancolombia.model.transferencia.HistoryCursor;
import co.com.bancolombia.model.transferencia.HistoryItem;
import co.com.bancolombia.model.transferencia.HistoryPage;
import co.com.bancolombia.model.transferencia.IdempotencyRecord;
import co.com.bancolombia.model.transferencia.LockedAccounts;
import co.com.bancolombia.model.transferencia.Transfer;
import co.com.bancolombia.model.transferencia.TransferApplication;
import co.com.bancolombia.model.transferencia.TransferCommand;
import co.com.bancolombia.model.transferencia.TransferConstants;
import co.com.bancolombia.model.transferencia.TransferPreview;
import co.com.bancolombia.model.transferencia.TransferReceipt;
import co.com.bancolombia.model.transferencia.TransferResult;
import co.com.bancolombia.model.transferencia.gateways.TransferRepository;
import reactor.core.publisher.Mono;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDateTime;
import java.time.DateTimeException;
import java.time.YearMonth;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Comparator;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;

public class TransferUseCase {
    private static final Pattern DESCRIPTION = Pattern.compile("[\\p{L}\\p{N} .,\\-]{0,60}");
    private static final Pattern ACCOUNT_NUMBER = Pattern.compile("\\d{10}");

    private final TransferRepository repository;
    private final String localCustomerId;

    public TransferUseCase(TransferRepository repository, String localCustomerId) {
        this.repository = repository;
        this.localCustomerId = localCustomerId;
    }

    public Mono<TransferResult> transfer(TransferCommand command, String customerId, String idempotencyKey) {
        return Mono.defer(() -> {
            if (command == null) return Mono.error(failure("CUERPO_INVALIDO", null, "Cuerpo obligatorio"));
            if (!isUuid(idempotencyKey))
                return Mono.error(failure("CLAVE_INVALIDA", "Idempotency-Key", "Idempotency-Key UUID obligatorio"));
            if (command.cuentaOrigenId() == null || command.cuentaOrigenId().isBlank())
                return Mono.error(failure("ACCESO_DENEGADO", null, "Cuenta no autorizada"));
            String owner = customerId == null || customerId.isBlank() ? localCustomerId : customerId;
            return repository.findAccountById(command.cuentaOrigenId())
                    .switchIfEmpty(Mono.error(failure("ACCESO_DENEGADO", null, "Cuenta no autorizada")))
                    .flatMap(origin -> {
                        if (!origin.customerId().equals(owner))
                            return Mono.error(failure("ACCESO_DENEGADO", null, "Cuenta no autorizada"));
                        TransferUseCaseException validation = validate(command);
                        if (validation != null) return Mono.error(validation);
                        if (command.simular()) return repository.findAccountByNumber(command.numeroCuentaDestino())
                                .switchIfEmpty(Mono.error(failure("CUENTA_DESTINO_INEXISTENTE", "numeroCuentaDestino",
                                        "La cuenta destino no existe")))
                                .flatMap(destination -> preview(command, origin, destination));
                        return apply(command, idempotencyKey, origin);
                    });
        });
    }

    public Mono<HistoryPage> history(String accountId, String customerId, int limit, String encodedCursor) {
        return Mono.defer(() -> {
            if (limit < 1 || limit > TransferConstants.MAX_HISTORY_LIMIT)
                return Mono.error(failure("LIMITE_INVALIDO", "limite", "El límite debe ser un entero entre 1 y 50"));
            String owner = customerId == null || customerId.isBlank() ? localCustomerId : customerId;
            return repository.findAccountById(accountId)
                    .switchIfEmpty(Mono.error(failure("ACCESO_DENEGADO", null, "Cuenta no autorizada")))
                    .flatMap(account -> {
                        if (!account.customerId().equals(owner))
                            return Mono.error(failure("ACCESO_DENEGADO", null, "Cuenta no autorizada"));
                        HistoryCursor cursor;
                        try {
                            cursor = decodeCursor(encodedCursor);
                        } catch (IllegalArgumentException | DateTimeException exception) {
                            return Mono.error(failure("CURSOR_INVALIDO", "cursor", "Cursor inválido"));
                        }
                        return repository.findHistory(accountId, cursor, limit + 1).flatMap(result -> {
                            List<Transfer> rows = new ArrayList<>(result);
                            rows.sort(Comparator.comparing(Transfer::date).reversed()
                                    .thenComparing(Transfer::id, Comparator.reverseOrder()));
                            boolean more = rows.size() > limit;
                            List<Transfer> page = new ArrayList<>(more ? rows.subList(0, limit) : rows);
                            String nextCursor = more ? encodeCursor(page.get(page.size() - 1)) : null;
                            Set<String> counterpartyIds = new HashSet<>();
                            for (Transfer transfer : page) {
                                counterpartyIds.add(accountId.equals(transfer.originId())
                                        ? transfer.destinationId() : transfer.originId());
                            }
                            return repository.findAccountNumbers(counterpartyIds).map(numbers -> {
                                List<HistoryItem> items = page.stream().map(transfer -> {
                                    String counterpartyId = accountId.equals(transfer.originId())
                                            ? transfer.destinationId() : transfer.originId();
                                    String number = numbers.get(counterpartyId);
                                    if (number == null) throw new IllegalStateException("Counterparty account is missing");
                                    return new HistoryItem(transfer.id(), transfer.date(), number, transfer.amount(),
                                            transfer.gmf(), transfer.description(), transfer.status());
                                }).toList();
                                return new HistoryPage(items, nextCursor);
                            });
                        });
                    });
        });
    }

    private Mono<TransferResult> apply(TransferCommand command, String key, Account origin) {
        String requestHash = hash(command);
        return repository.findIdempotency(key).<TransferResult>flatMap(saved -> {
            if (!saved.requestHash().equals(requestHash)) return Mono.error(conflict());
            return Mono.just(receipt(saved));
        }).switchIfEmpty(Mono.defer(() -> repository.findAccountByNumber(command.numeroCuentaDestino())
                .switchIfEmpty(Mono.error(failure("CUENTA_DESTINO_INEXISTENTE", "numeroCuentaDestino",
                        "La cuenta destino no existe")))
                .flatMap(destination -> {
                    TransferUseCaseException error = validateAccounts(origin, destination);
                    if (error != null) return Mono.error(error);
                    return repository.applyAtomically(key, requestHash, command,
                                    locked -> createApplication(command, locked))
                            .<TransferResult>map(application ->
                                    receipt(application.transfer(), application.totalDebit()))
                            .onErrorResume(errorCause -> replayAfterConflict(key, requestHash, errorCause));
                })));
    }

    private Mono<TransferResult> replayAfterConflict(String key, String requestHash, Throwable originalError) {
        return repository.findIdempotency(key).<TransferResult>flatMap(saved -> {
            if (!saved.requestHash().equals(requestHash)) return Mono.error(conflict());
            return Mono.just(receipt(saved));
        }).switchIfEmpty(Mono.error(originalError));
    }

    private Mono<TransferResult> preview(TransferCommand command, Account origin, Account destination) {
        TransferUseCaseException error = validateAccounts(origin, destination);
        if (error != null) return Mono.error(error);
        boolean ownTransfer = origin.customerId().equals(destination.customerId());
        String currentMonth = YearMonth.now(TransferConstants.COLOMBIA_ZONE).toString();
        long monthUsed = currentMonth.equals(origin.exemptMonth()) ? origin.exemptUsed() : 0;
        long exemptAvailable = origin.exempt() && !ownTransfer
                ? Math.max(0, TransferConstants.EXEMPT_MONTHLY_CAP - monthUsed) : 0;
        long gmf = calculateGmf(command.monto(), origin, ownTransfer, exemptAvailable);
        long totalDebit = command.monto() + gmf;
        if (origin.balance() < totalDebit)
            return Mono.error(failure("SALDO_INSUFICIENTE", "monto", "Saldo insuficiente"));
        return Mono.just(new TransferPreview(command.monto(), gmf, totalDebit));
    }

    private TransferApplication createApplication(TransferCommand command, LockedAccounts locked) {
        Account origin = locked.origin();
        Account destination = locked.destination();
        TransferUseCaseException error = validateAccounts(origin, destination);
        if (error != null) throw error;

        LocalDateTime now = LocalDateTime.now(TransferConstants.COLOMBIA_ZONE).truncatedTo(ChronoUnit.MICROS);
        String currentMonth = YearMonth.from(now).toString();
        boolean ownTransfer = origin.customerId().equals(destination.customerId());
        long monthUsed = currentMonth.equals(origin.exemptMonth()) ? origin.exemptUsed() : 0;
        long exemptAvailable = origin.exempt() && !ownTransfer
                ? Math.max(0, TransferConstants.EXEMPT_MONTHLY_CAP - monthUsed) : 0;
        long gmf = calculateGmf(command.monto(), origin, ownTransfer, exemptAvailable);
        long totalDebit = command.monto() + gmf;
        if (origin.balance() < totalDebit)
            throw failure("SALDO_INSUFICIENTE", "monto", "Saldo insuficiente");
        long exemptIncrease = origin.exempt() && !ownTransfer ? command.monto() : 0;
        Transfer transfer = new Transfer("T-" + UUID.randomUUID(), origin.id(), destination.id(),
                command.monto(), gmf, command.descripcion(), now, "APLICADA");
        return new TransferApplication(transfer, totalDebit, exemptIncrease, currentMonth);
    }

    private TransferUseCaseException validateAccounts(Account origin, Account destination) {
        if (!"activa".equals(origin.status()))
            return failure("CUENTA_NO_ACTIVA", "cuentaOrigenId", "La cuenta origen debe estar activa");
        if (!"activa".equals(destination.status()))
            return failure("CUENTA_NO_ACTIVA", "numeroCuentaDestino", "La cuenta debe estar activa");
        if (origin.id().equals(destination.id()))
            return failure("MISMA_CUENTA", "numeroCuentaDestino", "Origen y destino deben ser distintos");
        return null;
    }

    private TransferUseCaseException validate(TransferCommand command) {
        if (command.monto() < TransferConstants.MIN_AMOUNT || command.monto() > TransferConstants.MAX_AMOUNT)
            return failure("MONTO_INVALIDO", "monto", "El monto debe estar entre 1.000 y 50.000.000 pesos");
        if (command.numeroCuentaDestino() == null || !ACCOUNT_NUMBER.matcher(command.numeroCuentaDestino()).matches())
            return failure("CUENTA_DESTINO_INEXISTENTE", "numeroCuentaDestino", "Ingrese un número de cuenta válido");
        if (command.descripcion() != null && !DESCRIPTION.matcher(command.descripcion()).matches())
            return failure("DESCRIPCION_INVALIDA", "descripcion", "Use hasta 60 letras, números, espacios y . , -");
        return null;
    }

    private long calculateGmf(long amount, Account origin, boolean ownTransfer, long exemptAvailable) {
        if (ownTransfer) return 0;
        long taxableBase = origin.exempt() ? Math.max(0, amount - exemptAvailable) : amount;
        return (taxableBase * 4 + 500) / 1_000;
    }

    private TransferReceipt receipt(Transfer transfer, long totalDebit) {
        return new TransferReceipt(transfer.id(), transfer.status(), transfer.amount(), transfer.gmf(), totalDebit,
                transfer.date().atZone(TransferConstants.COLOMBIA_ZONE).toOffsetDateTime());
    }

    private TransferReceipt receipt(IdempotencyRecord saved) {
        return new TransferReceipt(saved.transferId(), "APLICADA", saved.amount(), saved.gmf(),
                saved.totalDebit(), saved.date().atZone(TransferConstants.COLOMBIA_ZONE).toOffsetDateTime());
    }

    private String hash(TransferCommand command) {
        String canonical = String.join("\n", command.cuentaOrigenId(), command.numeroCuentaDestino(),
                Long.toString(command.monto()), command.descripcion() == null ? "\u0000" : command.descripcion(),
                Boolean.toString(command.simular()));
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(canonical.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException(exception);
        }
    }

    private HistoryCursor decodeCursor(String cursor) {
        if (cursor == null || cursor.isBlank()) return null;
        String[] parts = new String(Base64.getUrlDecoder().decode(cursor), StandardCharsets.UTF_8).split("\\|", 2);
        if (parts.length != 2) throw new IllegalArgumentException("Invalid cursor");
        return new HistoryCursor(LocalDateTime.parse(parts[0]), parts[1]);
    }

    private String encodeCursor(Transfer transfer) {
        String payload = transfer.date() + "|" + transfer.id();
        return Base64.getUrlEncoder().withoutPadding().encodeToString(payload.getBytes(StandardCharsets.UTF_8));
    }

    private boolean isUuid(String value) {
        try {
            return value != null && UUID.fromString(value).toString().equalsIgnoreCase(value);
        } catch (IllegalArgumentException exception) {
            return false;
        }
    }

    private TransferUseCaseException conflict() {
        return failure("CLAVE_REUTILIZADA", "Idempotency-Key", "La clave ya se usó con otro cuerpo");
    }

    private TransferUseCaseException failure(String code, String field, String message) {
        return new TransferUseCaseException(code, field, message);
    }
}
