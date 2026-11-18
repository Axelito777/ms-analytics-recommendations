package cl.duoc.pedidos360.ms_analytics_recommendations.service;

import cl.duoc.pedidos360.ms_analytics_recommendations.dto.ProductScoreResponse;
import cl.duoc.pedidos360.ms_analytics_recommendations.dto.SummaryResponse;
import cl.duoc.pedidos360.ms_analytics_recommendations.model.UserEventType;
import cl.duoc.pedidos360.ms_analytics_recommendations.repository.UserEventRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Ranking global y resumen de eventos */
@Service
@RequiredArgsConstructor
public class AnalyticsService {

    private final UserEventRepository repository;
    private final ProductScoringService scoringService;
    private final Clock clock;

    @Transactional(readOnly = true)
    public List<ProductScoreResponse> topProducts(int limit) {
        return scoringService.rankingGlobal().stream().limit(limit).toList();
    }

    @Transactional(readOnly = true)
    public SummaryResponse summary() {
        // Todos los tipos aparecen, aunque tengan 0 eventos
        Map<String, Long> porTipo = new LinkedHashMap<>();
        for (UserEventType tipo : UserEventType.values()) {
            porTipo.put(tipo.name(), 0L);
        }
        repository.conteoPorTipo().forEach(c -> porTipo.put(c.getEventType().name(), c.getTotal()));

        Instant ahora = clock.instant();
        // "Última hora" según cuándo ocurrió el evento (occurredAt = timestamp o, si faltó, receivedAt)
        long ultimaHora = repository.countByOccurredAtGreaterThanEqual(ahora.minus(Duration.ofHours(1)));

        return new SummaryResponse(repository.count(), porTipo, repository.contarUsuariosDistintos(),
                ultimaHora, ahora);
    }
}
