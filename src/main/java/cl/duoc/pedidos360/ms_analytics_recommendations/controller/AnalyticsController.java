package cl.duoc.pedidos360.ms_analytics_recommendations.controller;

import cl.duoc.pedidos360.ms_analytics_recommendations.dto.ProductScoreResponse;
import cl.duoc.pedidos360.ms_analytics_recommendations.dto.RecommendationResponse;
import cl.duoc.pedidos360.ms_analytics_recommendations.dto.SummaryResponse;
import cl.duoc.pedidos360.ms_analytics_recommendations.security.JwtClaims;
import cl.duoc.pedidos360.ms_analytics_recommendations.service.AnalyticsService;
import cl.duoc.pedidos360.ms_analytics_recommendations.service.RecommendationService;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * Endpoints de analítica. El token ya fue validado por TokenRequiredInterceptor;
 * aquí solo se revisan los permisos de cada endpoint y se delega a los services.
 */
@RestController
@RequestMapping("/analytics")
@RequiredArgsConstructor
public class AnalyticsController {

    private final RecommendationService recommendationService;
    private final AnalyticsService analyticsService;
    private final JwtClaims jwtClaims;

    /** Propias, o de cualquier usuario si es Admin. El token se reenvía a productos-service para leer el catálogo */
    @GetMapping("/recommendations/{userId}")
    public RecommendationResponse recomendaciones(@RequestHeader("Authorization") String authHeader,
                                                  @PathVariable String userId) {
        jwtClaims.verificarMismoUsuario(authHeader, userId);
        return recommendationService.recomendar(userId, authHeader);
    }

    /** Cualquier token válido */
    @GetMapping("/top-products")
    public List<ProductScoreResponse> topProducts(
            @RequestParam(defaultValue = "10")
            @Min(value = 1, message = "limit debe ser al menos 1")
            @Max(value = 50, message = "limit no puede ser mayor que 50") int limit) {
        return analyticsService.topProducts(limit);
    }

    /** Solo Admin */
    @GetMapping("/summary")
    public SummaryResponse summary(@RequestHeader("Authorization") String authHeader) {
        jwtClaims.exigirAdmin(authHeader);
        return analyticsService.summary();
    }
}
