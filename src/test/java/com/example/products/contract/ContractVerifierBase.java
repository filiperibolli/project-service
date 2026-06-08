package com.example.products.contract;

import com.example.products.ApiExceptionHandler;
import com.example.products.Product;
import com.example.products.ProductController;
import com.example.products.ProductService;
import io.restassured.module.mockmvc.RestAssuredMockMvc;
import org.junit.jupiter.api.BeforeEach;
import org.mockito.Mockito;

import java.math.BigDecimal;
import java.util.List;

/**
 * Classe base dos testes de CONTRATO gerados pelo Spring Cloud Contract.
 *
 * <p>Configura o {@link RestAssuredMockMvc} com o {@link ProductController}
 * real e o {@link ProductService} MOCKADO, devolvendo dados que satisfazem o
 * contrato YAML em {@code src/test/resources/contracts/}. O plugin gera, a
 * partir dos contratos, testes que estendem esta classe e o stub publicável
 * para os consumidores.</p>
 */
public abstract class ContractVerifierBase {

    @BeforeEach
    void setup() {
        ProductService service = Mockito.mock(ProductService.class);

        Product product = new Product(1L, "Laptop", new BigDecimal("1500.00"));
        Mockito.when(service.findById(1L)).thenReturn(product);
        Mockito.when(service.findAll()).thenReturn(List.of(product));

        RestAssuredMockMvc.standaloneSetup(
                new ProductController(service),
                new ApiExceptionHandler());
    }
}
