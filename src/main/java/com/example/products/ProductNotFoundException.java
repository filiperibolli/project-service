package com.example.products;

/**
 * Lançada quando um produto não existe para o id informado.
 * Traduzida para HTTP 404 pelo {@link ApiExceptionHandler}.
 */
public class ProductNotFoundException extends RuntimeException {

    public ProductNotFoundException(Long id) {
        super("Produto não encontrado: " + id);
    }
}
