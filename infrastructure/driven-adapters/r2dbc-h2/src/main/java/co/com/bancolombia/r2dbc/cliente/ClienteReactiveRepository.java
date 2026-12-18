package co.com.bancolombia.r2dbc.cliente;

import org.springframework.data.repository.query.ReactiveQueryByExampleExecutor;
import org.springframework.data.repository.reactive.ReactiveCrudRepository;

public interface ClienteReactiveRepository extends ReactiveCrudRepository<ClienteData, Long>,
        ReactiveQueryByExampleExecutor<ClienteData> {
}
