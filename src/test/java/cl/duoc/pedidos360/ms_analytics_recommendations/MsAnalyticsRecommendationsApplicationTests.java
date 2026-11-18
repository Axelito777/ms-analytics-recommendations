package cl.duoc.pedidos360.ms_analytics_recommendations;

import cl.duoc.pedidos360.ms_analytics_recommendations.event.UserEventDto;
import cl.duoc.pedidos360.ms_analytics_recommendations.listener.UserEventListener;
import cl.duoc.pedidos360.ms_analytics_recommendations.model.UserEventType;
import cl.duoc.pedidos360.ms_analytics_recommendations.repository.UserEventRepository;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Contexto completo con H2 y SIN broker (perfil test: listener apagado).
 * Se llama al listener directamente para probar el flujo mensaje -> base de datos.
 */
@SpringBootTest
@ActiveProfiles("test")
class MsAnalyticsRecommendationsApplicationTests {

	@Autowired
	private UserEventListener listener;

	@Autowired
	private UserEventRepository repository;

	@Test
	void contextLoads() {
	}

	@Test
	void listenerGuardaEvento_yEsIdempotente() {
		UserEventDto dto = new UserEventDto("it-1", "oid-it", UserEventType.PRODUCT_VIEWED, 5L,
				"Deportivo", "Casio", null, Instant.now());
		ConsumerRecord<String, UserEventDto> record = new ConsumerRecord<>("user-events", 2, 7L, "oid-it", dto);

		listener.onUserEvent(record);
		listener.onUserEvent(record); // segunda entrega del mismo evento

		assertThat(repository.findAll()).filteredOn(e -> e.getEventId().equals("it-1"))
				.singleElement()
				.satisfies(e -> assertThat(e.getKafkaPartition()).isEqualTo(2));
	}
}
