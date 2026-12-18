package co.com.bancolombia.model.cliente.gateways;

import co.com.bancolombia.model.cliente.Cliente;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

public interface ClienteRepository {

    Mono<Cliente> guardar(Cliente cliente);

    Mono<Cliente> buscarPorId(Long id);

    Flux<Cliente> listarTodos();

    Mono<Void> eliminar(Long id);
}