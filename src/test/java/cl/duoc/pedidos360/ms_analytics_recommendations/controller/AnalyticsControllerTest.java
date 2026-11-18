package cl.duoc.pedidos360.ms_analytics_recommendations.controller;

import cl.duoc.pedidos360.ms_analytics_recommendations.dto.ProductScoreResponse;
import cl.duoc.pedidos360.ms_analytics_recommendations.dto.RecommendationResponse;
import cl.duoc.pedidos360.ms_analytics_recommendations.dto.SummaryResponse;
import cl.duoc.pedidos360.ms_analytics_recommendations.security.JwtClaims;
import cl.duoc.pedidos360.ms_analytics_recommendations.service.AnalyticsService;
import cl.duoc.pedidos360.ms_analytics_recommendations.service.RecommendationService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Base64;
import java.util.List;
import java.util.Map;

import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Capa web: services mockeados; interceptor y JwtClaims reales */
@WebMvcTest(AnalyticsController.class)
@Import(JwtClaims.class)
class AnalyticsControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private RecommendationService recommendationService;

    @MockitoBean
    private AnalyticsService analyticsService;

    private static String token(String payloadJson) {
        Base64.Encoder enc = Base64.getUrlEncoder().withoutPadding();
        return "Bearer eyJhbGciOiJub25lIn0." + enc.encodeToString(payloadJson.getBytes(StandardCharsets.UTF_8)) + ".firma";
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
        when(recommendationService.recomendar("ana")).thenReturn(new RecommendationResponse("ana", true,
                List.of("Deportivo"), List.of("Casio"), List.of(new ProductScoreResponse(1L, "Deportivo", "Casio", 10))));

        mockMvc.perform(get("/analytics/recommendations/ana").header("Authorization", TOKEN_ANA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.basadoEnHistorial").value(true))
                .andExpect(jsonPath("$.productos[0].productId").value(1));
    }

    @Test
    void recomendacionesDeOtro_sinAdmin_403() throws Exception {
        mockMvc.perform(get("/analytics/recommendations/luis").header("Authorization", TOKEN_ANA))
                .andExpect(status().isForbidden());
        verify(recommendationService, never()).recomendar("luis");
    }

    @Test
    void recomendacionesDeOtro_conAdmin_200() throws Exception {
        when(recommendationService.recomendar("luis"))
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
