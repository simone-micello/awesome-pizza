package com.awesomepizza.order;

import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.http.HttpStatusCode;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.TestPropertySource;
import org.springframework.web.client.RestClient;
import org.testcontainers.postgresql.PostgreSQLContainer;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@TestPropertySource(properties = {
        "awesome-pizza.security.pizzaiolo.username=pizzaiolo",
        "awesome-pizza.security.pizzaiolo.password=awesome-kitchen-pass"
})
public abstract class AbstractPostgresIntegrationTest {

    @ServiceConnection
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:16-alpine");

    static {
        POSTGRES.start();
    }

    @LocalServerPort
    protected int port;

    @Autowired
    protected JdbcTemplate jdbcTemplate;

    protected RestClient restClient;
    protected RestClient kitchenRestClient;

    @BeforeEach
    void resetDatabaseAndClients() {
        jdbcTemplate.execute("TRUNCATE TABLE order_items, orders RESTART IDENTITY CASCADE");
        restClient = baseRestClientBuilder().build();
        kitchenRestClient = baseRestClientBuilder()
                .defaultHeaders(headers -> headers.setBasicAuth("pizzaiolo", "awesome-kitchen-pass"))
                .build();
    }

    private RestClient.Builder baseRestClientBuilder() {
        return RestClient.builder()
                .baseUrl("http://localhost:" + port)
                .defaultStatusHandler(HttpStatusCode::isError, (request, response) -> {
                });
    }
}
