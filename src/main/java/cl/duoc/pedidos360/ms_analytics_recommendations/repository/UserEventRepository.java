package cl.duoc.pedidos360.ms_analytics_recommendations.repository;

import cl.duoc.pedidos360.ms_analytics_recommendations.config.EventWeights;
import cl.duoc.pedidos360.ms_analytics_recommendations.model.UserEvent;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;

/**
 * Consultas agregadas en JPQL. Los resultados se mapean a las proyecciones de abajo
 * (interfaces con getters) en vez de Object[], para que el código se lea fácil.
 */
public interface UserEventRepository extends JpaRepository<UserEvent, Long> {

    /** Suma ponderada de un evento según su tipo (ver EventWeights) */
    String PESO = "CASE e.eventType "
            + "WHEN cl.duoc.pedidos360.ms_analytics_recommendations.model.UserEventType.CART_CONFIRMED THEN " + EventWeights.CART_CONFIRMED + " "
            + "WHEN cl.duoc.pedidos360.ms_analytics_recommendations.model.UserEventType.ADDED_TO_CART THEN " + EventWeights.ADDED_TO_CART + " "
            + "WHEN cl.duoc.pedidos360.ms_analytics_recommendations.model.UserEventType.PRODUCT_VIEWED THEN " + EventWeights.PRODUCT_VIEWED + " "
            + "WHEN cl.duoc.pedidos360.ms_analytics_recommendations.model.UserEventType.REMOVED_FROM_CART THEN " + EventWeights.REMOVED_FROM_CART + " "
            + "ELSE 0 END";

    boolean existsByEventId(String eventId);

    /** Puntaje ponderado de cada producto considerando a TODOS los usuarios (sin cortar en 0) */
    @Query("SELECT e.productId AS productId, SUM(" + PESO + ") AS score "
            + "FROM UserEvent e GROUP BY e.productId")
    List<ProductScore> puntajeGlobalPorProducto();

    /** Puntaje ponderado de cada producto para UN usuario (sin cortar en 0) */
    @Query("SELECT e.productId AS productId, SUM(" + PESO + ") AS score "
            + "FROM UserEvent e WHERE e.userId = :userId GROUP BY e.productId")
    List<ProductScore> puntajeDelUsuarioPorProducto(@Param("userId") String userId);

    /** Productos que el usuario ya compró (CART_CONFIRMED) */
    @Query("SELECT DISTINCT e.productId FROM UserEvent e WHERE e.userId = :userId "
            + "AND e.eventType = cl.duoc.pedidos360.ms_analytics_recommendations.model.UserEventType.CART_CONFIRMED")
    List<Long> productosConfirmados(@Param("userId") String userId);

    /** Categorías no nulas recibidas, de la más antigua a la más nueva (la última gana) */
    @Query("SELECT e.productId AS productId, e.productCategory AS value FROM UserEvent e "
            + "WHERE e.productCategory IS NOT NULL ORDER BY e.occurredAt ASC, e.id ASC")
    List<ProductAttribute> categoriasRecibidas();

    /** Marcas no nulas recibidas, de la más antigua a la más nueva (la última gana) */
    @Query("SELECT e.productId AS productId, e.brand AS value FROM UserEvent e "
            + "WHERE e.brand IS NOT NULL ORDER BY e.occurredAt ASC, e.id ASC")
    List<ProductAttribute> marcasRecibidas();

    /** Cantidad de eventos por tipo */
    @Query("SELECT e.eventType AS eventType, COUNT(e) AS total FROM UserEvent e GROUP BY e.eventType")
    List<TypeCount> conteoPorTipo();

    @Query("SELECT COUNT(DISTINCT e.userId) FROM UserEvent e")
    long contarUsuariosDistintos();

    long countByOccurredAtGreaterThanEqual(Instant desde);

    // ------------------------------ proyecciones ------------------------------

    interface ProductScore {
        Long getProductId();
        Long getScore();
    }

    interface ProductAttribute {
        Long getProductId();
        String getValue();
    }

    interface TypeCount {
        cl.duoc.pedidos360.ms_analytics_recommendations.model.UserEventType getEventType();
        Long getTotal();
    }
}
