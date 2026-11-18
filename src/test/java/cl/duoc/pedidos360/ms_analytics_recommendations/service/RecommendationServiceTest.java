package cl.duoc.pedidos360.ms_analytics_recommendations.service;

import cl.duoc.pedidos360.ms_analytics_recommendations.dto.ProductScoreResponse;
import cl.duoc.pedidos360.ms_analytics_recommendations.dto.RecommendationResponse;
import cl.duoc.pedidos360.ms_analytics_recommendations.repository.UserEventRepository;
import cl.duoc.pedidos360.ms_analytics_recommendations.repository.UserEventRepository.ProductAttribute;
import cl.duoc.pedidos360.ms_analytics_recommendations.repository.UserEventRepository.ProductScore;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

/**
 * Catálogo de prueba (puntaje global):
 *   1 Deportivo/Casio 50 · 2 Deportivo/Seiko 40 · 3 Elegante/Rolex 30 · 4 Deportivo/Casio 20
 *   5 Smartwatch/Apple 15 · 6 Elegante/Omega 10 · 7 sin categoría/Casio 8 · 8 Smartwatch/Garmin -6 (=> 0)
 */
@ExtendWith(MockitoExtension.class)
class RecommendationServiceTest {

    @Mock
    private UserEventRepository repository;

    private RecommendationService service;

    record Score(Long productId, Long score) implements ProductScore {
        public Long getProductId() { return productId; }
        public Long getScore() { return score; }
    }

    record Attr(Long productId, String value) implements ProductAttribute {
        public Long getProductId() { return productId; }
        public String getValue() { return value; }
    }

    @BeforeEach
    void setUp() {
        service = new RecommendationService(repository, new ProductScoringService(repository));

        when(repository.puntajeGlobalPorProducto()).thenReturn(List.of(
                new Score(1L, 50L), new Score(2L, 40L), new Score(3L, 30L), new Score(4L, 20L),
                new Score(5L, 15L), new Score(6L, 10L), new Score(7L, 8L), new Score(8L, -6L)));
        when(repository.categoriasRecibidas()).thenReturn(List.of(
                new Attr(1L, "Deportivo"), new Attr(2L, "Deportivo"), new Attr(3L, "Elegante"),
                new Attr(4L, "Clasico"), new Attr(4L, "Deportivo"), // la última gana: 4 es Deportivo
                new Attr(5L, "Smartwatch"), new Attr(6L, "Elegante"), new Attr(8L, "Smartwatch")));
        when(repository.marcasRecibidas()).thenReturn(List.of(
                new Attr(1L, "Casio"), new Attr(2L, "Seiko"), new Attr(3L, "Rolex"), new Attr(4L, "Casio"),
                new Attr(5L, "Apple"), new Attr(6L, "Omega"), new Attr(7L, "Casio"), new Attr(8L, "Garmin")));
    }

    private List<Long> ids(RecommendationResponse r) {
        return r.productos().stream().map(ProductScoreResponse::productId).toList();
    }

    @Test
    void sinHistorial_devuelveTop5Globales() {
        when(repository.puntajeDelUsuarioPorProducto("nuevo")).thenReturn(List.of());
        when(repository.productosConfirmados("nuevo")).thenReturn(List.of());

        RecommendationResponse r = service.recomendar("nuevo");

        assertThat(r.basadoEnHistorial()).isFalse();
        assertThat(r.topCategorias()).isEmpty();
        assertThat(ids(r)).containsExactly(1L, 2L, 3L, 4L, 5L);
    }

    @Test
    void conHistorial_priorizaSuCategoriaYMarca_porPopularidadGlobal() {
        // El usuario miró y agregó relojes Elegante (Omega y Rolex)
        when(repository.puntajeDelUsuarioPorProducto("ana")).thenReturn(List.of(
                new Score(6L, 4L), new Score(3L, 1L)));
        when(repository.productosConfirmados("ana")).thenReturn(List.of());

        RecommendationResponse r = service.recomendar("ana");

        assertThat(r.basadoEnHistorial()).isTrue();
        assertThat(r.topCategorias()).containsExactly("Elegante");
        assertThat(r.topMarcas()).containsExactly("Omega", "Rolex");
        // Primero los Elegante por popularidad (3 y 6), luego se completa con top globales
        assertThat(ids(r)).containsExactly(3L, 6L, 1L, 2L, 4L);
    }

    @Test
    void excluyeLoQueYaCompro() {
        // Compró el 1 (Deportivo/Casio) y miró el 2
        when(repository.puntajeDelUsuarioPorProducto("luis")).thenReturn(List.of(
                new Score(1L, 6L), new Score(2L, 1L)));
        when(repository.productosConfirmados("luis")).thenReturn(List.of(1L));

        RecommendationResponse r = service.recomendar("luis");

        assertThat(r.topCategorias()).containsExactly("Deportivo");
        assertThat(ids(r)).doesNotContain(1L)
                // Deportivo (2, 4) + Casio sin categoría (7, entra por marca) primero; luego completa
                .containsExactly(2L, 4L, 7L, 3L, 5L);
    }

    @Test
    void productoSinCategoria_noAportaAfinidadDeCategoria_peroSiDeMarca() {
        // Solo interactuó con el 7 (sin categoría, marca Casio)
        when(repository.puntajeDelUsuarioPorProducto("sofi")).thenReturn(List.of(new Score(7L, 3L)));
        when(repository.productosConfirmados("sofi")).thenReturn(List.of());

        RecommendationResponse r = service.recomendar("sofi");

        assertThat(r.topCategorias()).isEmpty();
        assertThat(r.topMarcas()).containsExactly("Casio");
        assertThat(ids(r)).startsWith(1L, 4L, 7L); // los Casio, por popularidad
    }

    @Test
    void puntajesNegativos_secortanEnCero_yNoCuentanComoHistorial() {
        // Agregó y quitó el 5 dos veces: 3 - 3 + 3 - 3 - 3 = -3 => 0
        when(repository.puntajeDelUsuarioPorProducto("pepe")).thenReturn(List.of(new Score(5L, -3L)));
        when(repository.productosConfirmados("pepe")).thenReturn(List.of());

        RecommendationResponse r = service.recomendar("pepe");

        assertThat(r.basadoEnHistorial()).isFalse();
        assertThat(r.productos()).allSatisfy(p -> assertThat(p.score()).isGreaterThanOrEqualTo(0));
    }

    @Test
    void rankingGlobal_cortaNegativosEnCeroYQuedanAlFinal() {
        List<ProductScoreResponse> ranking = new ProductScoringService(repository).rankingGlobal();

        assertThat(ranking).last().satisfies(p -> {
            assertThat(p.productId()).isEqualTo(8L);
            assertThat(p.score()).isZero();
        });
        assertThat(ranking.get(3).category()).isEqualTo("Deportivo"); // última categoría recibida del 4
    }
}
