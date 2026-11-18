package cl.duoc.pedidos360.ms_analytics_recommendations.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;

/**
 * Evento de usuario guardado. eventId es único: si Kafka entrega dos veces el mismo
 * mensaje, no se duplica.
 *
 * Tiempos:
 *  - timestamp:  cuándo ocurrió según el productor (puede venir null)
 *  - receivedAt: cuándo lo recibió este servicio
 *  - occurredAt: el que se usa en las consultas = timestamp, o receivedAt si timestamp vino null
 */
@Entity
@Table(name = "user_events", indexes = {
        @Index(name = "idx_user_events_user", columnList = "userId"),
        @Index(name = "idx_user_events_product", columnList = "productId"),
        @Index(name = "idx_user_events_occurred", columnList = "occurredAt")
})
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class UserEvent {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 64)
    private String eventId;

    @Column(nullable = false)
    private String userId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private UserEventType eventType;

    @Column(nullable = false)
    private Long productId;

    private String productCategory;

    private String brand;

    private Integer quantity;

    private Instant timestamp;

    @Column(nullable = false)
    private Instant receivedAt;

    @Column(nullable = false)
    private Instant occurredAt;

    /** Partición y offset de Kafka (muestran que un mismo userId cae siempre en la misma partición) */
    private int kafkaPartition;
    private long kafkaOffset;
}
