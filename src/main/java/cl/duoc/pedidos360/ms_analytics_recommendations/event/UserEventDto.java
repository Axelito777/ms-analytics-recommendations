package cl.duoc.pedidos360.ms_analytics_recommendations.event;

import cl.duoc.pedidos360.ms_analytics_recommendations.model.UserEventType;

import java.time.Instant;

/**
 * Mensaje del tópico user-events. Es el CONTRATO con productos-service y carrito-service:
 * los productores deben usar exactamente estos campos y nombres.
 */
public record UserEventDto(
        String eventId,          // UUID único (para no guardar duplicados)
        String userId,           // claim oid del JWT; también es la KEY del mensaje
        UserEventType eventType,
        Long productId,
        String productCategory,  // puede venir null
        String brand,            // puede venir null
        Integer quantity,        // null en PRODUCT_VIEWED
        Instant timestamp) {     // cuándo ocurrió; puede venir null
}
