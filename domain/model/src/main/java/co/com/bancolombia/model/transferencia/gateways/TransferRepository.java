package co.com.bancolombia.model.transferencia.gateways;

import co.com.bancolombia.model.cuenta.Account;
import co.com.bancolombia.model.transferencia.HistoryCursor;
import co.com.bancolombia.model.transferencia.IdempotencyRecord;
import co.com.bancolombia.model.transferencia.LockedAccounts;
import co.com.bancolombia.model.transferencia.Transfer;
import co.com.bancolombia.model.transferencia.TransferApplication;
import co.com.bancolombia.model.transferencia.TransferCommand;
import reactor.core.publisher.Mono;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;

public interface TransferRepository {
    Mono<Account> findAccountById(String accountId);

    Mono<Account> findAccountByNumber(String accountNumber);

    Mono<IdempotencyRecord> findIdempotency(String key);

    Mono<TransferApplication> applyAtomically(String key, String requestHash, TransferCommand command,
                                               Function<LockedAccounts, TransferApplication> createApplication);

    Mono<List<Transfer>> findHistory(String accountId, HistoryCursor cursor, int limit);

    Mono<Map<String, String>> findAccountNumbers(Set<String> accountIds);
}
