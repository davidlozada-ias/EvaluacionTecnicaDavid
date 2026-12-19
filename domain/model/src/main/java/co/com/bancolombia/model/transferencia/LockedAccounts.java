package co.com.bancolombia.model.transferencia;

import co.com.bancolombia.model.cuenta.Account;

public record LockedAccounts(Account origin, Account destination) {
}
