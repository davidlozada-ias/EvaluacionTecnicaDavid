package co.com.bancolombia.usecase.cliente;

import co.com.bancolombia.model.cliente.Cliente;
import co.com.bancolombia.model.cliente.gateways.ClienteRepository;
import lombok.RequiredArgsConstructor;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

@RequiredArgsConstructor
public class ClienteUseCase {

    private final ClienteRepository clienteRepository;

    public Mono<Cliente> guardar(Cliente cliente) {

        return Mono.defer(() -> {

            if (cliente == null) {
                return Mono.error(
                        new IllegalArgumentException(
                                "El cliente es obligatorio"
                        )
                );
            }

            if (cliente.getDocumento() == null ||
                    cliente.getDocumento().isBlank()) {

                return Mono.error(
                        new IllegalArgumentException(
                                "El documento es obligatorio"
                        )
                );
            }

            return clienteRepository.guardar(cliente);
        });
    }

    // Consultar cliente por ID
    public Mono<Cliente> buscarPorId(Long id) {
        return clienteRepository.buscarPorId(id);
    }

    // Listar todos los clientes
    public Flux<Cliente> listarTodos() {
        return clienteRepository.listarTodos();
    }

    // Eliminar cliente
    public Mono<Void> eliminar(Long id) {
        return clienteRepository.eliminar(id);
    }
}