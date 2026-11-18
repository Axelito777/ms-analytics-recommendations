package cl.duoc.pedidos360.ms_analytics_recommendations.dto;

import java.time.Instant;
import java.util.Map;

/** Resumen general de eventos (solo Admin) */
public record SummaryResponse(
        long totalEventos,
        Map<String, Long> eventosPorTipo,
        long usuariosDistintos,
        long eventosUltimaHora,
        Instant generadoEn) {
}
