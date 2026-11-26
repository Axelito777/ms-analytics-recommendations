package cl.duoc.pedidos360.ms_analytics_recommendations.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

import java.time.Duration;

/**
 * Cliente HTTP hacia productos-service para leer el catálogo real (candidatos + nombre, precio e imagen).
 * En la EC2 los servicios están en el mismo docker-compose: PRODUCTOS_URL=http://productos-service:8081.
 * Timeout corto: si productos-service tarda, se recomienda solo con los eventos (ver ProductosClient).
 */
@Configuration
public class ProductosClientConfig {

    @Bean
    public RestClient productosRestClient(@Value("${productos.url:http://localhost:8081}") String url,
                                          @Value("${productos.timeout-ms:1500}") int timeoutMs) {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(Duration.ofMillis(timeoutMs));
        factory.setReadTimeout(Duration.ofMillis(timeoutMs));
        return RestClient.builder().baseUrl(url).requestFactory(factory).build();
    }
}
