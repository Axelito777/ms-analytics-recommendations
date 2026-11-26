package cl.duoc.pedidos360.ms_analytics_recommendations.controller;

import cl.duoc.pedidos360.ms_analytics_recommendations.config.SecurityConfig;
import cl.duoc.pedidos360.ms_analytics_recommendations.dto.ProductScoreResponse;
import cl.duoc.pedidos360.ms_analytics_recommendations.dto.RecommendationResponse;
import cl.duoc.pedidos360.ms_analytics_recommendations.dto.RecommendedProductResponse;
import cl.duoc.pedidos360.ms_analytics_recommendations.dto.SummaryResponse;
import cl.duoc.pedidos360.ms_analytics_recommendations.security.JwtClaims;
import cl.duoc.pedidos360.ms_analytics_recommendations.service.AnalyticsService;
import cl.duoc.pedidos360.ms_analytics_recommendations.service.RecommendationService;
import cl.duoc.pedidos360.ms_analytics_recommendations.support.TokenDePrueba;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.convention.TestBean;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import tools.jackson.databind.json.JsonMapper;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Capa web: services mockeados; interceptor y JwtClaims reales */
@WebMvcTest(AnalyticsController.class)
@Import({JwtClaims.class, SecurityConfig.class})
class AnalyticsControllerTest {

    @Autowired
    private MockMvc mockMvc;

    /** Decoder con la llave RSA de prueba + validadores de producción (sin red) */
    @TestBean
    private JwtDecoder jwtDecoder;

    static JwtDecoder jwtDecoder() {
        return TokenDePrueba.decoder();
    }

    @MockitoBean
    private RecommendationService recommendationService;

    @MockitoBean
    private AnalyticsService analyticsService;

    /**
     * Mismos claims de siempre, pero firmados con la llave RSA de prueba (SecurityConfig ahora valida la firma).
     * Si el payload no trae scp se agrega "analytics.read", el scope que exige el Gateway.
     */
    @SuppressWarnings("unchecked")
    private static String token(String payloadJson) {
        Map<String, Object> claims = new HashMap<>(JsonMapper.builder().build().readValue(payloadJson, Map.class));
        claims.putIfAbsent("scp", "analytics.read");
        return TokenDePrueba.bearer(claims);
    }

    private static final String TOKEN_ANA = token("{\"oid\":\"ana\",\"roles\":[\"User\"]}");
    private static final String TOKEN_ADMIN = token("{\"oid\":\"admin\",\"roles\":[\"Admin\"]}");

    @Test
    void sinToken_401_enTodosLosEndpoints() throws Exception {
        mockMvc.perform(get("/analytics/top-products")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/analytics/summary")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/analytics/recommendations/ana")).andExpect(status().isUnauthorized());
    }

    @Test
    void tokenIlegible_401() throws Exception {
        mockMvc.perform(get("/analytics/top-products").header("Authorization", "Bearer basura"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void recomendacionesPropias_200() throws Exception {
        when(recommendationService.recomendar("ana", TOKEN_ANA)).thenReturn(new RecommendationResponse("ana", true,
                List.of("Deportivo"), List.of("Casio"), List.of(new RecommendedProductResponse(1L, "Casio G-Shock", new BigDecimal("89990"),
                        "https://img/1.png", "Deportivo", "Casio", 10, "Porque te interesan los relojes Deportivo"))));

        mockMvc.perform(get("/analytics/recommendations/ana").header("Authorization", TOKEN_ANA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.basadoEnHistorial").value(true))
                .andExpect(jsonPath("$.productos[0].productId").value(1))
                .andExpect(jsonPath("$.productos[0].nombre").value("Casio G-Shock"))
                .andExpect(jsonPath("$.productos[0].precio").value(89990))
                .andExpect(jsonPath("$.productos[0].imagenUrl").value("https://img/1.png"))
                .andExpect(jsonPath("$.productos[0].motivo").value("Porque te interesan los relojes Deportivo"));
    }

    @Test
    void recomendacionesDeOtro_sinAdmin_403() throws Exception {
        mockMvc.perform(get("/analytics/recommendations/luis").header("Authorization", TOKEN_ANA))
                .andExpect(status().isForbidden());
        verify(recommendationService, never()).recomendar(eq("luis"), any());
    }

    @Test
    void recomendacionesDeOtro_conAdmin_200() throws Exception {
        when(recommendationService.recomendar("luis", TOKEN_ADMIN))
                .thenReturn(new RecommendationResponse("luis", false, List.of(), List.of(), List.of()));

        mockMvc.perform(get("/analytics/recommendations/luis").header("Authorization", TOKEN_ADMIN))
                .andExpect(status().isOk());
    }

    @Test
    void recomendaciones_tokenSinOid_401() throws Exception {
        mockMvc.perform(get("/analytics/recommendations/ana").header("Authorization", token("{\"roles\":[]}")))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void topProducts_cualquierTokenValido_conLimitePorDefecto10() throws Exception {
        when(analyticsService.topProducts(10)).thenReturn(List.of(new ProductScoreResponse(1L, null, "Casio", 7)));

        mockMvc.perform(get("/analytics/top-products").header("Authorization", token("{\"oid\":\"x\"}")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].score").value(7));
    }

    @Test
    void topProducts_limiteFueraDeRango_400() throws Exception {
        mockMvc.perform(get("/analytics/top-products").param("limit", "0").header("Authorization", TOKEN_ANA))
                .andExpect(status().isBadRequest());
        mockMvc.perform(get("/analytics/top-products").param("limit", "51").header("Authorization", TOKEN_ANA))
                .andExpect(status().isBadRequest());
        mockMvc.perform(get("/analytics/top-products").param("limit", "abc").header("Authorization", TOKEN_ANA))
                .andExpect(status().isBadRequest());
        verify(analyticsService, never()).topProducts(anyInt());
    }

    @Test
    void summary_soloAdmin() throws Exception {
        when(analyticsService.summary()).thenReturn(new SummaryResponse(9, Map.of("PRODUCT_VIEWED", 4L), 2, 1, Instant.now()));

        mockMvc.perform(get("/analytics/summary").header("Authorization", TOKEN_ANA))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/analytics/summary").header("Authorization", token("{\"oid\":\"x\"}")))
                .andExpect(status().isForbidden()); // sin claim roles = lista vacía
        mockMvc.perform(get("/analytics/summary").header("Authorization", TOKEN_ADMIN))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalEventos").value(9));
    }
}
