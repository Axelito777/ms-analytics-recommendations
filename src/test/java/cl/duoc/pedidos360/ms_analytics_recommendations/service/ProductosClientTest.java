package cl.duoc.pedidos360.ms_analytics_recommendations.service;

import cl.duoc.pedidos360.ms_analytics_recommendations.dto.ProductoCatalogo;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

/** Lectura del catálogo de productos-service sin red (MockRestServiceServer) y política fail-open */
class ProductosClientTest {

    private static final String BEARER = "Bearer token-del-usuario";
    private static final String URL = "http://productos-service:8081/productos";

    private MockRestServiceServer server;
    private ProductosClient client;

    @BeforeEach
    void setUp() {
        RestClient.Builder builder = RestClient.builder().baseUrl("http://productos-service:8081");
        server = MockRestServiceServer.bindTo(builder).build();
        client = new ProductosClient(builder.build());
    }

    @Test
    void catalogo_reenviaElToken_eIgnoraCamposQueNoSeUsan() {
        server.expect(requestTo(URL))
                .andExpect(method(HttpMethod.GET))
                .andExpect(header("Authorization", BEARER))
                .andRespond(withSuccess("""
                        [{"id":1,"marca":"Casio","modelo":"G-Shock","descripcion":"Resistente","precio":89990,
                          "stock":5,"categoria":"Deportivo","imagenUrl":"https://img/1.png"}]
                        """, MediaType.APPLICATION_JSON));

        Optional<List<ProductoCatalogo>> catalogo = client.obtenerCatalogo(BEARER);

        assertThat(catalogo).isPresent();
        ProductoCatalogo reloj = catalogo.get().get(0);
        assertThat(reloj.nombre()).isEqualTo("Casio G-Shock");
        assertThat(reloj.precio()).isEqualByComparingTo("89990");
        assertThat(reloj.categoria()).isEqualTo("Deportivo");
        assertThat(reloj.imagenUrl()).isEqualTo("https://img/1.png");
        server.verify();
    }

    @Test
    void productosCaido_devuelveVacio_failOpen() {
        server.expect(requestTo(URL)).andRespond(withStatus(HttpStatus.SERVICE_UNAVAILABLE));

        assertThat(client.obtenerCatalogo(BEARER)).isEmpty();
    }

    @Test
    void tokenRechazado_devuelveVacio_failOpen() {
        server.expect(requestTo(URL)).andRespond(withStatus(HttpStatus.UNAUTHORIZED));

        assertThat(client.obtenerCatalogo(BEARER)).isEmpty();
    }

    @Test
    void sinToken_noLlamaAProductos() {
        assertThat(client.obtenerCatalogo(null)).isEmpty();
        assertThat(client.obtenerCatalogo(" ")).isEmpty();
        server.verify(); // no se esperaba ninguna llamada
    }
}
