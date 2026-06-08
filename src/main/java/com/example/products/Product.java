package com.example.products;

import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;

/**
 * Entidade JPA de produto.
 *
 * <p>O preço é {@link BigDecimal} de propósito: valores monetários NUNCA devem
 * ser representados como {@code double}/{@code float}, pois ponto flutuante
 * binário introduz erros de arredondamento.</p>
 */
@Entity
public class Product {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @NotBlank(message = "name não pode ser vazio")
    private String name;

    @NotNull(message = "price é obrigatório")
    @DecimalMin(value = "0.0", inclusive = false, message = "price deve ser maior que zero")
    private BigDecimal price;

    protected Product() {
        // Exigido pelo JPA.
    }

    public Product(String name, BigDecimal price) {
        this.name = name;
        this.price = price;
    }

    public Product(Long id, String name, BigDecimal price) {
        this.id = id;
        this.name = name;
        this.price = price;
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public BigDecimal getPrice() {
        return price;
    }

    public void setPrice(BigDecimal price) {
        this.price = price;
    }
}
