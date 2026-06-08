package com.example.products;

import io.restassured.RestAssured;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.lessThan;

/**
 * TOPO DA PIRÂMIDE — teste E2E / smoke.
 *
 * <p>Usa REST Assured contra um serviço JÁ IMPLANTADO, em uma URL configurável
 * via {@code -DbaseUrl=...}. Valida que o serviço está de pé.</p>
 *
 * <p>Marcado com {@code @Tag("e2e")}: por padrão é EXCLUÍDO do build
 * (propriedade {@code excludedGroups=e2e} no pom). Para rodar isoladamente:</p>
 * <pre>mvn test -Dgroups=e2e -DexcludedGroups= -DbaseUrl=http://localhost:8080</pre>
 */
@Tag("e2e")
class ProductApiE2ETest {

    private static String baseUrl() {
        return System.getProperty("baseUrl", "http://localhost:8080");
    }

    @Test
    void serviceIsUp_listProductsReturns200() {
        RestAssured.baseURI = baseUrl();

        given()
                .when()
                .get("/products")
                .then()
                .statusCode(200)
                .time(lessThan(2000L));
    }
}
