package com.example.products;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

/**
 * BASE DA PIRÂMIDE — testes unitários.
 *
 * <p>Exercitam o {@link ProductService} com o {@link ProductRepository}
 * mockado via Mockito. São rápidos: NÃO sobem contexto Spring nem banco.
 * Rodam no Surefire (sufixo {@code *Test}, fase {@code test}).</p>
 */
@ExtendWith(MockitoExtension.class)
class ProductServiceTest {

    @Mock
    private ProductRepository repository;

    @InjectMocks
    private ProductService service;

    @Test
    void create_persistsAndReturnsProduct() {
        Product input = new Product("Teclado", new BigDecimal("199.90"));
        Product saved = new Product(1L, "Teclado", new BigDecimal("199.90"));
        when(repository.save(any(Product.class))).thenReturn(saved);

        Product result = service.create(input);

        assertThat(result.getId()).isEqualTo(1L);
        assertThat(result.getName()).isEqualTo("Teclado");
        assertThat(result.getPrice()).isEqualByComparingTo("199.90");
    }

    @Test
    void findById_returnsProduct_whenExists() {
        Product existing = new Product(42L, "Monitor", new BigDecimal("1200.00"));
        when(repository.findById(42L)).thenReturn(Optional.of(existing));

        Product result = service.findById(42L);

        assertThat(result.getName()).isEqualTo("Monitor");
    }

    @Test
    void findById_throws_whenNotFound() {
        when(repository.findById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.findById(99L))
                .isInstanceOf(ProductNotFoundException.class)
                .hasMessageContaining("99");
    }

    @Test
    void findAll_returnsAllProducts() {
        when(repository.findAll()).thenReturn(List.of(
                new Product(1L, "A", new BigDecimal("10.00")),
                new Product(2L, "B", new BigDecimal("20.00"))));

        assertThat(service.findAll()).hasSize(2);
    }
}
