package cl.duoc.pedidos360.ms_analytics_recommendations.dto;

import java.util.List;

/**
 * Recomendaciones para un usuario.
 * basadoEnHistorial=false significa que no había historial útil y se devolvieron los más populares.
 */
public record RecommendationResponse(
        String userId,
        boolean basadoEnHistorial,
        List<String> topCategorias,
        List<String> topMarcas,
        List<RecommendedProductResponse> productos) {
}
