package cl.duoc.pedidos360.ms_analytics_recommendations.dto;

/**
 * Producto con su puntaje ponderado global (ya cortado en 0).
 * category y brand son los últimos valores no nulos recibidos para ese producto (pueden ser null).
 */
public record ProductScoreResponse(Long productId, String category, String brand, long score) {
}
