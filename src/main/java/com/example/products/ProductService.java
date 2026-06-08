package com.example.products;

import org.springframework.stereotype.Service;

import java.util.List;

/**
 * Regras de negócio de produtos. É o principal alvo dos testes UNITÁRIOS:
 * com o {@link ProductRepository} mockado, exercitamos a lógica sem subir
 * contexto Spring nem banco.
 */
@Service
public class ProductService {

    private final ProductRepository repository;

    public ProductService(ProductRepository repository) {
        this.repository = repository;
    }

    public Product create(Product product) {
        return repository.save(product);
    }

    public Product findById(Long id) {
        return repository.findById(id)
                .orElseThrow(() -> new ProductNotFoundException(id));
    }

    public List<Product> findAll() {
        return repository.findAll();
    }
}
