package co.com.bancolombia;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.boot.webtestclient.autoconfigure.AutoConfigureWebTestClient;
import org.springframework.r2dbc.core.DatabaseClient;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.http.MediaType;
import org.springframework.test.web.reactive.server.WebTestClient;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.reactive.function.client.WebClientResponseException;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.time.Duration;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureWebTestClient
@ActiveProfiles("test")
class TransferApiTest {
    @Autowired
    WebTestClient client;
    @Autowired
    DatabaseClient database;
    @LocalServerPort
    int port;

    @Test
    void sameCustomerTransferHasNoGmfAndIsIdempotent() {
        String key = UUID.randomUUID().toString();
        String body = """
                {"cuentaOrigenId":"C-002","numeroCuentaDestino":"4012345678","monto":1000,"descripcion":"Traslado propio","simular":false}
                """;

        var first = client.post().uri("/api/v1/transferencias")
                .header("X-Cliente-Id", "CLI-01").header("Idempotency-Key", key)
                .contentType(MediaType.APPLICATION_JSON).bodyValue(body).exchange()
                .expectStatus().isCreated().expectBody().jsonPath("$.gmf").isEqualTo(0)
                .jsonPath("$.monto").isEqualTo(1000).returnResult().getResponseBody();
        var second = client.post().uri("/api/v1/transferencias")
                .header("X-Cliente-Id", "CLI-01").header("Idempotency-Key", key)
                .contentType(MediaType.APPLICATION_JSON).bodyValue(body).exchange()
                .expectStatus().isCreated().expectBody().jsonPath("$.gmf").isEqualTo(0)
                .jsonPath("$.monto").isEqualTo(1000).returnResult().getResponseBody();
        assertThat(second).isEqualTo(first);
    }

    @Test
    void thirdPartyTransferCalculatesFourPerThousand() {
        client.post().uri("/api/v1/transferencias")
                .header("X-Cliente-Id", "CLI-04").header("Idempotency-Key", UUID.randomUUID().toString())
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue("""
                        {"cuentaOrigenId":"C-005","numeroCuentaDestino":"4098761234","monto":150000,"simular":true}
                        """).exchange().expectStatus().isOk()
                .expectBody().jsonPath("$.gmf").isEqualTo(600)
                .jsonPath("$.debitoTotal").isEqualTo(150600)
                .jsonPath("$.id").doesNotExist()
                .jsonPath("$.estado").doesNotExist();
    }

    @Test
    void exemptMonthlyQuotaTaxesOnlyTheExcessAndRoundsHalfUp() {
        client.post().uri("/api/v1/transferencias")
                .header("X-Cliente-Id", "CLI-01").header("Idempotency-Key", UUID.randomUUID().toString())
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue("""
                        {"cuentaOrigenId":"C-001","numeroCuentaDestino":"4098761234","monto":1000000,"simular":true}
                        """).exchange().expectStatus().isOk()
                .expectBody().jsonPath("$.gmf").isEqualTo(2000)
                .jsonPath("$.debitoTotal").isEqualTo(1002000);
        client.post().uri("/api/v1/transferencias")
                .header("X-Cliente-Id", "CLI-04").header("Idempotency-Key", UUID.randomUUID().toString())
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue("""
                        {"cuentaOrigenId":"C-005","numeroCuentaDestino":"4098761234","monto":1125,"simular":true}
                        """).exchange().expectStatus().isOk()
                .expectBody().jsonPath("$.gmf").isEqualTo(5);
    }

    @Test
    void rejectsUnauthorizedAccountAndInvalidAmount() {
        client.post().uri("/api/v1/transferencias")
                .header("X-Cliente-Id", "CLI-02").header("Idempotency-Key", UUID.randomUUID().toString())
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue("""
                        {"cuentaOrigenId":"C-001","numeroCuentaDestino":"4098761234","monto":999}
                        """).exchange().expectStatus().isForbidden();
        client.post().uri("/api/v1/transferencias")
                .header("X-Cliente-Id", "CLI-01").header("Idempotency-Key", UUID.randomUUID().toString())
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue("""
                        {"cuentaOrigenId":"C-001","numeroCuentaDestino":"4098761234","monto":999}
                        """).exchange().expectStatus().isEqualTo(422)
                .expectBody().jsonPath("$.codigo").isEqualTo("MONTO_INVALIDO");
    }

    @Test
    void rejectsBlockedAndSameAccountsInsufficientBalanceAndInvalidDescription() {
        post("CLI-01", """
                        {"cuentaOrigenId":"C-001","numeroCuentaDestino":"4055512340","monto":1000,"simular":true}
                        """).expectStatus().isEqualTo(422).expectBody().jsonPath("$.codigo").isEqualTo("CUENTA_NO_ACTIVA");
        post("CLI-03", """
                        {"cuentaOrigenId":"C-004","numeroCuentaDestino":"4098761234","monto":1000,"simular":true}
                        """).expectStatus().isEqualTo(422).expectBody().jsonPath("$.codigo").isEqualTo("CUENTA_NO_ACTIVA");
        post("CLI-01", """
                        {"cuentaOrigenId":"C-001","numeroCuentaDestino":"4012345678","monto":1000,"simular":true}
                        """).expectStatus().isEqualTo(422).expectBody().jsonPath("$.codigo").isEqualTo("MISMA_CUENTA");
        post("CLI-01", """
                        {"cuentaOrigenId":"C-001","numeroCuentaDestino":"4098761234","monto":5000000,"simular":true}
                        """).expectStatus().isEqualTo(422).expectBody().jsonPath("$.codigo").isEqualTo("SALDO_INSUFICIENTE");
        post("CLI-01", """
                        {"cuentaOrigenId":"C-001","numeroCuentaDestino":"4098761234","monto":1000,"descripcion":"arriendo #1","simular":true}
                        """).expectStatus().isEqualTo(422).expectBody().jsonPath("$.codigo").isEqualTo("DESCRIPCION_INVALIDA");
        post("CLI-01", """
                        {"cuentaOrigenId":"C-001","numeroCuentaDestino":"4098761235","monto":1000,"simular":true}
                        """).expectStatus().isEqualTo(422).expectBody().jsonPath("$.codigo").isEqualTo("CUENTA_DESTINO_INEXISTENTE");
    }

    @Test
    void rejectsReusedKeyWithDifferentBodyAndMissingKey() {
        String key = UUID.randomUUID().toString();
        client.post().uri("/api/v1/transferencias")
                        .header("X-Cliente-Id", "CLI-01").header("Idempotency-Key", key)
                        .contentType(MediaType.APPLICATION_JSON)
                        .bodyValue("""
                                {"cuentaOrigenId":"C-002","numeroCuentaDestino":"4012345678","monto":1000,"simular":false}
                                """).exchange().expectStatus().isCreated();
        client.post().uri("/api/v1/transferencias")
                        .header("X-Cliente-Id", "CLI-01").header("Idempotency-Key", key)
                        .contentType(MediaType.APPLICATION_JSON)
                        .bodyValue("""
                                {"cuentaOrigenId":"C-002","numeroCuentaDestino":"4012345678","monto":2000,"simular":false}
                                """).exchange().expectStatus().isEqualTo(409)
                        .expectBody().jsonPath("$.codigo").isEqualTo("CLAVE_REUTILIZADA");
        client.post().uri("/api/v1/transferencias")
                        .header("X-Cliente-Id", "CLI-01").contentType(MediaType.APPLICATION_JSON)
                        .bodyValue("""
                                {"cuentaOrigenId":"C-002","numeroCuentaDestino":"4012345678","monto":1000}
                                """).exchange().expectStatus().isBadRequest();
    }

    @Test
    void concurrentTransfersRecalculateExemptQuotaUnderAccountLock() {
        database.sql("UPDATE cuentas SET saldo = 2004000, usado_exento_mes = 17500000, mes_exento = :month WHERE id = 'C-001'")
                                .bind("month", YearMonth.now(java.time.ZoneId.of("America/Bogota")).toString())
                                .fetch().rowsUpdated().block(Duration.ofSeconds(5));
        WebClient webClient = WebClient.builder().baseUrl("http://localhost:" + port).build();
        Mono<Integer> first = concurrentTransfer(webClient, UUID.randomUUID().toString());
        Mono<Integer> second = concurrentTransfer(webClient, UUID.randomUUID().toString());

        List<Integer> statuses = Flux.merge(first, second).collectList().block(Duration.ofSeconds(10));

        assertThat(statuses).containsExactlyInAnyOrder(201, 422);
    }

    private Mono<Integer> concurrentTransfer(WebClient webClient, String key) {
        return webClient.post().uri("/api/v1/transferencias")
                                .header("X-Cliente-Id", "CLI-01").header("Idempotency-Key", key)
                                .contentType(MediaType.APPLICATION_JSON)
                                .bodyValue("""
                                        {"cuentaOrigenId":"C-001","numeroCuentaDestino":"4098761234","monto":1000000,"simular":false}
                                        """)
                                .retrieve().toBodilessEntity().map(response -> response.getStatusCode().value())
                                .onErrorResume(WebClientResponseException.class, error -> Mono.just(error.getStatusCode().value()));
    }

    @Test
    void historyUsesMaskedCounterpartyAndCursorPagination() {
        insertHistoryTransfer("T-PAGINATION-1", LocalDateTime.of(2099, 1, 1, 0, 0));
        insertHistoryTransfer("T-PAGINATION-2", LocalDateTime.of(2100, 1, 1, 0, 0));
        try {
            AtomicReference<String> cursor = new AtomicReference<>();
            client.get().uri("/api/v1/cuentas/C-001/transferencias?limite=1")
                    .header("X-Cliente-Id", "CLI-01").exchange().expectStatus().isOk()
                    .expectBody().jsonPath("$.items.length()").isEqualTo(1)
                    .jsonPath("$.items[0].id").isEqualTo("T-PAGINATION-2")
                    .jsonPath("$.items[0].cuentaContraparte").isEqualTo("XXXXXX1234")
                    .jsonPath("$.items[0].fecha").value(value ->
                            assertThat(value.toString()).endsWith("-05:00"))
                    .jsonPath("$.siguienteCursor").value(value -> cursor.set(value.toString()));
            client.get().uri(uriBuilder -> uriBuilder.path("/api/v1/cuentas/C-001/transferencias")
                            .queryParam("limite", 1).queryParam("cursor", cursor.get()).build())
                    .header("X-Cliente-Id", "CLI-01").exchange().expectStatus().isOk()
                    .expectBody().jsonPath("$.items[0].id").isEqualTo("T-PAGINATION-1")
                    .jsonPath("$.siguienteCursor").isNotEmpty();
            client.get().uri("/api/v1/cuentas/C-001/transferencias")
                    .header("X-Cliente-Id", "CLI-02").exchange().expectStatus().isForbidden();
        } finally {
            database.sql("DELETE FROM transferencias WHERE id IN ('T-PAGINATION-1', 'T-PAGINATION-2')")
                    .fetch().rowsUpdated().block(Duration.ofSeconds(5));
        }
    }

    private void insertHistoryTransfer(String id, LocalDateTime date) {
        String historyKey = date.format(java.time.format.DateTimeFormatter.ofPattern("yyyyMMddHHmmssSSSSSS"))
                + "|" + id;
        database.sql("INSERT INTO transferencias (id, origen_id, destino_id, monto, gmf, descripcion, fecha, estado, history_key) " +
                        "VALUES (:id, 'C-001', 'C-003', 1000, 0, 'Página', :date, 'APLICADA', :historyKey)")
                .bind("id", id).bind("date", date).bind("historyKey", historyKey)
                .fetch().rowsUpdated().block(Duration.ofSeconds(5));
    }

    private WebTestClient.ResponseSpec post(String customer, String body) {
        return client.post().uri("/api/v1/transferencias")
                .header("X-Cliente-Id", customer).header("Idempotency-Key", UUID.randomUUID().toString())
                .contentType(MediaType.APPLICATION_JSON).bodyValue(body).exchange();
    }
}
