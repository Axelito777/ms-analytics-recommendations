package cl.duoc.pedidos360.ms_analytics_recommendations.service;

import cl.duoc.pedidos360.ms_analytics_recommendations.dto.ProductScoreResponse;
import cl.duoc.pedidos360.ms_analytics_recommendations.dto.ProductoCatalogo;
import cl.duoc.pedidos360.ms_analytics_recommendations.dto.RecommendationResponse;
import cl.duoc.pedidos360.ms_analytics_recommendations.dto.RecommendedProductResponse;
import cl.duoc.pedidos360.ms_analytics_recommendations.repository.UserEventRepository;
import cl.duoc.pedidos360.ms_analytics_recommendations.repository.UserEventRepository.ProductAttribute;
import cl.duoc.pedidos360.ms_analytics_recommendations.repository.UserEventRepository.ProductScore;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.when;

/**
 * Catálogo de prueba (puntaje global):
 *   1 Deportivo/Casio 50 · 2 Deportivo/Seiko 40 · 3 Elegante/Rolex 30 · 4 Deportivo/Casio 20
 *   5 Smartwatch/Apple 15 · 6 Elegante/Omega 10 · 7 sin categoría/Casio 8 · 8 Smartwatch/Garmin -6 (=> 0)
 *
 * Los primeros tests simulan productos-service caído (fail-open: solo eventos, como antes).
 * Los tests "conCatalogo_" usan el catálogo real: 1..7 más 9 Elegante/Tissot y 10 Smartwatch/Garmin
 * (sin eventos), y sin el 8 (borrado del catálogo).
 */
@ExtendWith(MockitoExtension.class)
class RecommendationServiceTest {

    private static final String BEARER = "Bearer token-del-usuario";

    @Mock
    private UserEventRepository repository;

    @Mock
    private ProductosClient productosClient;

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
        service = new RecommendationService(repository, new ProductScoringService(repository), productosClient);
        // Por defecto productos-service no responde (lenient: no todos los tests piden recomendaciones)
        lenient().when(productosClient.obtenerCatalogo(any())).thenReturn(Optional.empty());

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
        return r.productos().stream().map(RecommendedProductResponse::productId).toList();
    }

    @Test
    void sinHistorial_devuelveTop5Globales() {
        when(repository.puntajeDelUsuarioPorProducto("nuevo")).thenReturn(List.of());
        when(repository.productosConfirmados("nuevo")).thenReturn(List.of());

        RecommendationResponse r = service.recomendar("nuevo", BEARER);

        assertThat(r.basadoEnHistorial()).isFalse();
        assertThat(r.topCategorias()).isEmpty();
        assertThat(ids(r)).containsExactly(1L, 2L, 3L, 4L, 5L);
        // Sin catálogo no hay nombre/precio/imagen, pero sí motivo
        assertThat(r.productos().get(0).nombre()).isNull();
        assertThat(r.productos().get(0).motivo()).isEqualTo("Popular en la tienda");
    }

    @Test
    void conHistorial_priorizaSuCategoriaYMarca_porPopularidadGlobal() {
        // El usuario miró y agregó relojes Elegante (Omega y Rolex)
        when(repository.puntajeDelUsuarioPorProducto("ana")).thenReturn(List.of(
                new Score(6L, 4L), new Score(3L, 1L)));
        when(repository.productosConfirmados("ana")).thenReturn(List.of());

        RecommendationResponse r = service.recomendar("ana", BEARER);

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

        RecommendationResponse r = service.recomendar("luis", BEARER);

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

        RecommendationResponse r = service.recomendar("sofi", BEARER);

        assertThat(r.topCategorias()).isEmpty();
        assertThat(r.topMarcas()).containsExactly("Casio");
        assertThat(ids(r)).startsWith(1L, 4L, 7L); // los Casio, por popularidad
        assertThat(r.productos().get(2).motivo()).isEqualTo("Porque te interesa la marca Casio");
    }

    @Test
    void puntajesNegativos_secortanEnCero_yNoCuentanComoHistorial() {
        // Agregó y quitó el 5 dos veces: 3 - 3 + 3 - 3 - 3 = -3 => 0
        when(repository.puntajeDelUsuarioPorProducto("pepe")).thenReturn(List.of(new Score(5L, -3L)));
        when(repository.productosConfirmados("pepe")).thenReturn(List.of());

        RecommendationResponse r = service.recomendar("pepe", BEARER);

        assertThat(r.basadoEnHistorial()).isFalse();
        assertThat(r.productos()).allSatisfy(p -> assertThat(p.score()).isGreaterThanOrEqualTo(0));
    }

    // ---------- Con el catálogo real de productos-service ----------

    private static ProductoCatalogo reloj(long id, String marca, String modelo, String categoria) {
        return new ProductoCatalogo(id, marca, modelo, BigDecimal.valueOf(100_000 + id), categoria,
                "https://img/" + id + ".png");
    }

    private void conCatalogo() {
        when(productosClient.obtenerCatalogo(BEARER)).thenReturn(Optional.of(List.of(
                reloj(1, "Casio", "G-Shock", "Deportivo"), reloj(2, "Seiko", "5 Sports", "Deportivo"),
                reloj(3, "Rolex", "Submariner", "Elegante"), reloj(4, "Casio", "Edifice", "Deportivo"),
                reloj(5, "Apple", "Watch", "Smartwatch"), reloj(6, "Omega", "Seamaster", "Elegante"),
                reloj(7, "Casio", "Vintage", null),
                reloj(9, "Tissot", "PRX", "Elegante"), reloj(10, "Garmin", "Fenix", "Smartwatch"))));
    }

    @Test
    void conCatalogo_usuarioNuevo_traeLosMasPopularesConNombrePrecioImagenYMotivo() {
        conCatalogo();
        when(repository.puntajeDelUsuarioPorProducto("nuevo")).thenReturn(List.of());
        when(repository.productosConfirmados("nuevo")).thenReturn(List.of());

        RecommendationResponse r = service.recomendar("nuevo", BEARER);

        assertThat(r.basadoEnHistorial()).isFalse();
        assertThat(ids(r)).containsExactly(1L, 2L, 3L, 4L, 5L);
        RecommendedProductResponse primero = r.productos().get(0);
        assertThat(primero.nombre()).isEqualTo("Casio G-Shock");
        assertThat(primero.precio()).isEqualByComparingTo("100001");
        assertThat(primero.imagenUrl()).isEqualTo("https://img/1.png");
        assertThat(primero.motivo()).isEqualTo("Popular en la tienda");
    }

    @Test
    void conCatalogo_despuesDeVerDosDeLaMismaCategoria_lasRecomendacionesCambian() {
        conCatalogo();
        when(repository.productosConfirmados("eva")).thenReturn(List.of());
        // 1ª llamada: sin historial. 2ª llamada: vio el Omega (6) y el Tissot (9), ambos Elegante
        when(repository.puntajeDelUsuarioPorProducto("eva")).thenReturn(
                List.of(),
                List.of(new Score(6L, 1L), new Score(9L, 1L)));

        RecommendationResponse antes = service.recomendar("eva", BEARER);
        RecommendationResponse despues = service.recomendar("eva", BEARER);

        assertThat(ids(antes)).containsExactly(1L, 2L, 3L, 4L, 5L);
        assertThat(despues.topCategorias()).containsExactly("Elegante");
        // Primero los Elegante por popularidad (el 9 entra aunque nadie más lo haya visto), luego completa
        assertThat(ids(despues)).containsExactly(3L, 6L, 9L, 1L, 2L);
        assertThat(despues.productos().get(2).motivo()).isEqualTo("Porque te interesan los relojes Elegante");
    }

    @Test
    void conCatalogo_despuesDeComprar_loCompradoDesaparece() {
        conCatalogo();
        when(repository.puntajeDelUsuarioPorProducto("ana")).thenReturn(List.of(new Score(3L, 3L)));
        // 1ª llamada: aún no compra. 2ª llamada: confirmó el carrito con el Rolex (3)
        when(repository.productosConfirmados("ana")).thenReturn(List.of(), List.of(3L));

        RecommendationResponse antes = service.recomendar("ana", BEARER);
        RecommendationResponse despues = service.recomendar("ana", BEARER);

        assertThat(ids(antes)).contains(3L);
        assertThat(ids(despues)).doesNotContain(3L).startsWith(6L, 9L);
    }

    @Test
    void conCatalogo_siYaComproTodoLoConocido_igualRecomiendaDelCatalogo() {
        conCatalogo();
        when(repository.puntajeDelUsuarioPorProducto("max")).thenReturn(List.of(new Score(1L, 6L)));
        when(repository.productosConfirmados("max")).thenReturn(List.of(1L, 2L, 3L, 4L, 5L, 6L, 7L, 8L));

        // Antes (solo eventos) quedaba vacío: todo lo conocido ya estaba comprado
        // (con otro token el mock responde Optional.empty(): productos-service "caído")
        assertThat(service.recomendar("max", "sin-catalogo").productos()).isEmpty();

        // Con el catálogo aparecen los relojes que nadie ha visto todavía
        RecommendationResponse r = service.recomendar("max", BEARER);
        assertThat(ids(r)).containsExactly(9L, 10L);
        assertThat(r.productos()).allSatisfy(p -> assertThat(p.motivo()).isEqualTo("Te puede gustar"));
    }

    @Test
    void conCatalogo_unProductoBorradoDelCatalogo_noSeRecomienda() {
        conCatalogo(); // el 8 ya no está en el catálogo
        when(repository.puntajeDelUsuarioPorProducto("sol")).thenReturn(List.of(new Score(8L, 5L)));
        when(repository.productosConfirmados("sol")).thenReturn(List.of());

        RecommendationResponse r = service.recomendar("sol", BEARER);

        assertThat(ids(r)).doesNotContain(8L);
        assertThat(r.basadoEnHistorial()).isFalse(); // un reloj borrado no aporta afinidad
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
