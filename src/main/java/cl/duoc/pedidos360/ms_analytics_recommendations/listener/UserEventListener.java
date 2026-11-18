package cl.duoc.pedidos360.ms_analytics_recommendations.listener;

import cl.duoc.pedidos360.ms_analytics_recommendations.config.KafkaTopics;
import cl.duoc.pedidos360.ms_analytics_recommendations.event.UserEventDto;
import cl.duoc.pedidos360.ms_analytics_recommendations.service.UserEventService;
import lombok.RequiredArgsConstructor;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

/**
 * Consume user-events en el grupo analytics-recommendations-group.
 * Solo traduce el mensaje y delega al service (sin lógica de negocio).
 */
@Component
@RequiredArgsConstructor
public class UserEventListener {

    private final UserEventService userEventService;

    @KafkaListener(topics = KafkaTopics.USER_EVENTS, groupId = KafkaTopics.ANALYTICS_GROUP)
    public void onUserEvent(ConsumerRecord<String, UserEventDto> record) {
        userEventService.registrar(record.value(), record.partition(), record.offset());
    }
}
