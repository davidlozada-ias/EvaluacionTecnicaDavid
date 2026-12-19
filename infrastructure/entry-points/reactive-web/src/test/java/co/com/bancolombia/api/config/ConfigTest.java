package co.com.bancolombia.api.config;

import co.com.bancolombia.api.Handler;
import co.com.bancolombia.api.RouterRest;
import co.com.bancolombia.model.transferencia.HistoryPage;
import co.com.bancolombia.usecase.transferencia.TransferUseCase;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webflux.test.autoconfigure.WebFluxTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.web.reactive.server.WebTestClient;
import reactor.core.publisher.Mono;

import java.util.List;

@ContextConfiguration(classes = {RouterRest.class, Handler.class})
@WebFluxTest
@Import({CorsConfig.class, SecurityHeadersConfig.class})
@org.springframework.test.context.TestPropertySource(properties = "cors.allowed-origins=http://localhost:4200")
class ConfigTest {

    @Autowired
    private WebTestClient webTestClient;
    @MockitoBean
    private TransferUseCase transferUseCase;

    @Test
    void corsConfigurationShouldAllowOrigins() {
        org.mockito.Mockito.when(transferUseCase.history("C-001", null, 20, null))
                .thenReturn(Mono.just(new HistoryPage(List.of(), null)));
        webTestClient.get()
                .uri("/api/v1/cuentas/C-001/transferencias")
                .exchange()
                .expectStatus().isOk()
                .expectHeader().valueEquals("Content-Security-Policy",
                        "default-src 'self'; frame-ancestors 'self'; form-action 'self'")
                .expectHeader().valueEquals("Strict-Transport-Security", "max-age=31536000; includeSubDomains; preload")
                .expectHeader().valueEquals("X-Content-Type-Options", "nosniff")
                .expectHeader().doesNotExist("Server")
                .expectHeader().valueEquals("Cache-Control", "no-store")
                .expectHeader().valueEquals("Pragma", "no-cache")
                .expectHeader().valueEquals("Referrer-Policy", "strict-origin-when-cross-origin");
    }

}