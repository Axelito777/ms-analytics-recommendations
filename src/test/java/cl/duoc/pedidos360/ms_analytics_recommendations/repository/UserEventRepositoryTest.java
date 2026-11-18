package cl.duoc.pedidos360.ms_analytics_recommendations.repository;

import cl.duoc.pedidos360.ms_analytics_recommendations.model.UserEvent;
import cl.duoc.pedidos360.ms_analytics_recommendations.model.UserEventType;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.test.context.ActiveProfiles;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;

/** Verifica las consultas JPQL contra H2 real */
@DataJpaTest
@ActiveProfiles("test")
class UserEventRepositoryTest {

    @Autowired
    private UserEventRepository repository;

    private final Instant base = Instant.parse("2026-11-16T12:00:00Z");
    private int segundos = 0;

    private void evento(String user, UserEventType tipo, long producto, String categoria, String marca) {
        Instant t = base.plusSeconds(segundos++);
        repository.save(UserEvent.builder()
                .eventId(UUID.randomUUID().toString()).userId(user).eventType(tipo).productId(producto)
                .productCategory(categoria).brand(marca).timestamp(t).receivedAt(t).occurredAt(t)
                .build());
    }

    @BeforeEach
    void datos() {
        // Producto 1: vista(1) + agregado(3) + compra(5) de ana; vista(1) de luis => 10
        evento("ana", UserEventType.PRODUCT_VIEWED, 1, "Deportivo", "Casio");
        evento("ana", UserEventType.ADDED_TO_CART, 1, null, "Casio");
        evento("ana", UserEventType.CART_CONFIRMED, 1, null, "Casio");
        evento("luis", UserEventType.PRODUCT_VIEWED, 1, "Deportivo", "Casio");
        // Producto 2: agregado(3) + quitado(-3) + quitado(-3) de luis => -3 (se corta en 0 en el service)
        evento("luis", UserEventType.ADDED_TO_CART, 2, null, "Seiko");
        evento("luis", UserEventType.REMOVED_FROM_CART, 2, null, "Seiko");
        evento("luis", UserEventType.REMOVED_FROM_CART, 2, null, "Seiko");
        // Producto 3: categoría cambia, la última es "Elegante"
        evento("ana", UserEventType.PRODUCT_VIEWED, 3, "Clasico", "Rolex");
        evento("ana", UserEventType.PRODUCT_VIEWED, 3, "Elegante", "Rolex");
    }

    private Map<Long, Long> aMapa(java.util.List<UserEventRepository.ProductScore> filas) {
        return filas.stream().collect(Collectors.toMap(
                UserEventRepository.ProductScore::getProductId, UserEventRepository.ProductScore::getScore));
    }

    @Test
    void puntajeGlobalPonderado() {
        Map<Long, Long> puntajes = aMapa(repository.puntajeGlobalPorProducto());

        assertThat(puntajes).containsEntry(1L, 10L).containsEntry(2L, -3L).containsEntry(3L, 2L);
    }

    @Test
    void puntajeDelUsuario() {
        assertThat(aMapa(repository.puntajeDelUsuarioPorProducto("ana")))
                .containsOnly(Map.entry(1L, 9L), Map.entry(3L, 2L));
    }

    @Test
    void productosConfirmados() {
        assertThat(repository.productosConfirmados("ana")).containsExactly(1L);
        assertThat(repository.productosConfirmados("luis")).isEmpty();
    }

    @Test
    void categoriasEnOrdenCronologico_laUltimaGana() {
        var categorias3 = repository.categoriasRecibidas().stream()
                .filter(a -> a.getProductId() == 3L).map(UserEventRepository.ProductAttribute::getValue).toList();

        assertThat(categorias3).containsExactly("Clasico", "Elegante");
    }

    @Test
    void conteosParaElResumen() {
        Map<UserEventType, Long> porTipo = repository.conteoPorTipo().stream().collect(Collectors.toMap(
                UserEventRepository.TypeCount::getEventType, UserEventRepository.TypeCount::getTotal));

        assertThat(porTipo).containsEntry(UserEventType.PRODUCT_VIEWED, 4L)
                .containsEntry(UserEventType.REMOVED_FROM_CART, 2L);
        assertThat(repository.contarUsuariosDistintos()).isEqualTo(2);
        assertThat(repository.countByOccurredAtGreaterThanEqual(base.plusSeconds(7))).isEqualTo(2);
    }
}
