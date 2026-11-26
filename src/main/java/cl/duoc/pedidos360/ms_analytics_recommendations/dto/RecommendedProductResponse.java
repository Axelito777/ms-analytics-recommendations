package cl.duoc.pedidos360.ms_analytics_recommendations.dto;

import java.math.BigDecimal;

/**
 * Producto recomendado, listo para dibujar la tarjeta (el frontend no necesita otra llamada).
 * nombre, precio e imagenUrl vienen del catálogo; son null si productos-service no respondió.
 * motivo explica por qué se recomienda (ej. "Porque te interesan los relojes Deportivo").
 */
public record RecommendedProductResponse(
        Long productId,
        String nombre,
        BigDecimal precio,
        String imagenUrl,
        String category,
        String brand,
        long score,
        String motivo) {
}
