package cl.duoc.pedidos360.ms_analytics_recommendations.service;

import cl.duoc.pedidos360.ms_analytics_recommendations.event.UserEventDto;
import cl.duoc.pedidos360.ms_analytics_recommendations.model.UserEvent;
import cl.duoc.pedidos360.ms_analytics_recommendations.model.UserEventType;
import cl.duoc.pedidos360.ms_analytics_recommendations.repository.UserEventRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class UserEventServiceTest {

    private static final Instant AHORA = Instant.parse("2026-11-16T15:00:00Z");

    @Mock
    private UserEventRepository repository;

    private UserEventService service() {
        return new UserEventService(repository, Clock.fixed(AHORA, ZoneOffset.UTC));
    }

    private UserEventDto dto(String eventId, Instant timestamp) {
        return new UserEventDto(eventId, "oid-1", UserEventType.ADDED_TO_CART, 10L, "Deportivo", "Casio", 2, timestamp);
    }

    @Test
    void guardaConPartitionOffsetYTimestampDelEvento() {
        Instant ocurrio = Instant.parse("2026-11-16T14:59:00Z");
        when(repository.existsByEventId("e1")).thenReturn(false);

        service().registrar(dto("e1", ocurrio), 1, 42L);

        ArgumentCaptor<UserEvent> captor = ArgumentCaptor.forClass(UserEvent.class);
        verify(repository).save(captor.capture());
        UserEvent e = captor.getValue();
        assertThat(e.getOccurredAt()).isEqualTo(ocurrio);
        assertThat(e.getReceivedAt()).isEqualTo(AHORA);
        assertThat(e.getKafkaPartition()).isEqualTo(1);
        assertThat(e.getKafkaOffset()).isEqualTo(42L);
        assertThat(e.getQuantity()).isEqualTo(2);
    }

    @Test
    void sinTimestamp_usaReceivedAt() {
        when(repository.existsByEventId("e2")).thenReturn(false);

        service().registrar(dto("e2", null), 0, 1L);

        ArgumentCaptor<UserEvent> captor = ArgumentCaptor.forClass(UserEvent.class);
        verify(repository).save(captor.capture());
        assertThat(captor.getValue().getTimestamp()).isNull();
        assertThat(captor.getValue().getOccurredAt()).isEqualTo(AHORA);
    }

    @Test
    void eventIdRepetido_seIgnora() {
        when(repository.existsByEventId("e1")).thenReturn(true);

        service().registrar(dto("e1", AHORA), 0, 1L);

        verify(repository, never()).save(any());
    }

    @Test
    void eventoIncompleto_seDescartaSinGuardar() {
        service().registrar(new UserEventDto("e3", null, UserEventType.PRODUCT_VIEWED, 1L, null, null, null, AHORA), 0, 1L);
        service().registrar(null, 0, 2L);

        verify(repository, never()).save(any());
    }
}
