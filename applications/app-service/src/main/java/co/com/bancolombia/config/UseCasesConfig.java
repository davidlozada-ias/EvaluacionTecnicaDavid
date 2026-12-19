package co.com.bancolombia.config;

import co.com.bancolombia.model.transferencia.gateways.TransferRepository;
import co.com.bancolombia.usecase.transferencia.TransferUseCase;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class UseCasesConfig {
    @Bean
    public TransferUseCase transferUseCase(TransferRepository repository,
                                           @Value("${local.customer-id:CLI-01}") String localCustomerId) {
        return new TransferUseCase(repository, localCustomerId);
    }
}
