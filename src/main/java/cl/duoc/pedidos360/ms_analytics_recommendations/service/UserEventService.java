package cl.duoc.pedidos360.ms_analytics_recommendations.service;

import cl.duoc.pedidos360.ms_analytics_recommendations.event.UserEventDto;
import cl.duoc.pedidos360.ms_analytics_recommendations.model.UserEvent;
import cl.duoc.pedidos360.ms_analytics_recommendations.repository.UserEventRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.Instant;

/**
 * Guarda los eventos recibidos desde Kafka.
 * Idempotente: Kafka entrega "al menos una vez", así que si el eventId ya existe se ignora.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class UserEventService {

    private final UserEventRepository repository;
    private final Clock clock;

    public void registrar(UserEventDto dto, int particion, long offset) {
        // Un evento incompleto no sirve para analítica: se descarta sin reintentar
        if (dto == null || dto.eventId() == null || dto.userId() == null
                || dto.eventType() == null || dto.productId() == null) {
            log.warn("Evento incompleto descartado (partición={} offset={}): {}", particion, offset, dto);
            return;
        }
        if (repository.existsByEventId(dto.eventId())) {
            log.info("Evento {} ya guardado, se ignora (entrega duplicada)", dto.eventId());
            return;
        }

        Instant recibido = clock.instant();
        try {
            repository.save(UserEvent.builder()
                    .eventId(dto.eventId())
                    .userId(dto.userId())
                    .eventType(dto.eventType())
                    .productId(dto.productId())
                    .productCategory(dto.productCategory())
                    .brand(dto.brand())
                    .quantity(dto.quantity())
                    .timestamp(dto.timestamp())
                    .receivedAt(recibido)
                    // Si el productor no mandó timestamp, usamos la hora de llegada
                    .occurredAt(dto.timestamp() != null ? dto.timestamp() : recibido)
                    .kafkaPartition(particion)
                    .kafkaOffset(offset)
                    .build());
            log.info("Evento {} {} usuario={} producto={} (partición={} offset={})",
                    dto.eventId(), dto.eventType(), dto.userId(), dto.productId(), particion, offset);
        } catch (DataIntegrityViolationException e) {
            // Dos entregas simultáneas del mismo evento: la restricción unique evita el duplicado
            log.info("Evento {} ya guardado (carrera), se ignora", dto.eventId());
        }
    }
}
