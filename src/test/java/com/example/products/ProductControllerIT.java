package com.example.products;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import static org.hamcrest.Matchers.is;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * MEIO DA PIRÂMIDE — testes de integração.
 *
 * <p>Sobem o contexto Spring completo ({@code @SpringBootTest}) contra um
 * PostgreSQL REAL provido pelo Testcontainers. Exercitam o fluxo
 * controller → service → repository → banco, validando persistência de verdade.
 * Rodam no Failsafe (sufixo {@code *IT}, fase {@code verify}).</p>
 *
 * <p>Requer Docker disponível no runner (no GitLab, via {@code docker:dind}).</p>
 */
@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
class ProductControllerIT {

    @Container
    static PostgreSQLContainer<?> postgres =
            new PostgreSQLContainer<>("postgres:16-alpine");

    @DynamicPropertySource
    static void datasourceProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", postgres::getJdbcUrl);
        registry.add("spring.datasource.username", postgres::getUsername);
        registry.add("spring.datasource.password", postgres::getPassword);
        registry.add("spring.jpa.hibernate.ddl-auto", () -> "create-drop");
    }

    @Autowired
    private MockMvc mockMvc;

    @Test
    void createThenFetch_persistsInRealDatabase() throws Exception {
        String body = """
                {"name": "Cadeira Gamer", "price": 899.99}
                """;

        String location = mockMvc.perform(post("/products")
                        .contentType("application/json")
                        .content(body))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").exists())
                .andExpect(jsonPath("$.name", is("Cadeira Gamer")))
                .andReturn()
                .getResponse()
                .getContentAsString();

        // Extrai o id retornado e recupera via GET, provando que foi persistido.
        Long id = com.jayway.jsonpath.JsonPath.parse(location).read("$.id", Long.class);

        mockMvc.perform(get("/products/{id}", id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name", is("Cadeira Gamer")))
                .andExpect(jsonPath("$.price", is(899.99)));
    }

    @Test
    void getMissing_returns404() throws Exception {
        mockMvc.perform(get("/products/{id}", 999999))
                .andExpect(status().isNotFound());
    }

    @Test
    void createInvalid_returns400() throws Exception {
        String invalid = """
                {"name": "", "price": -5}
                """;

        mockMvc.perform(post("/products")
                        .contentType("application/json")
                        .content(invalid))
                .andExpect(status().isBadRequest());
    }
}
