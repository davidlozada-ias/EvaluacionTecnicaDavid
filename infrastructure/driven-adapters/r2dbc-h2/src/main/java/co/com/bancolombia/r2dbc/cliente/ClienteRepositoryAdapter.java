package co.com.bancolombia.r2dbc.cliente;

import co.com.bancolombia.model.cliente.Cliente;
import co.com.bancolombia.model.cliente.gateways.ClienteRepository;
import co.com.bancolombia.r2dbc.helper.ReactiveAdapterOperations;
import org.reactivecommons.utils.ObjectMapper;
import org.springframework.stereotype.Repository;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

@Repository
public class ClienteRepositoryAdapter extends ReactiveAdapterOperations<Cliente, ClienteData, Long, ClienteReactiveRepository>
        implements ClienteRepository {

    public ClienteRepositoryAdapter(ClienteReactiveRepository repository, ObjectMapper mapper) {
        super(repository, mapper, data -> mapper.map(data, Cliente.class));
    }

    @Override
    public Mono<Cliente> guardar(Cliente cliente) {
        return save(cliente);
    }

    @Override
    public Mono<Cliente> buscarPorId(Long id) {
        return findById(id);
    }

    @Override
    public Flux<Cliente> listarTodos() {
        return findAll();
    }

    @Override
    public Mono<Void> eliminar(Long id) {
        return repository.deleteById(id);
    }
}
