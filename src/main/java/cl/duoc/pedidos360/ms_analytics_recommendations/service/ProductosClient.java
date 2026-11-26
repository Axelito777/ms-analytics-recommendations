package cl.duoc.pedidos360.ms_analytics_recommendations.service;

import cl.duoc.pedidos360.ms_analytics_recommendations.dto.ProductoCatalogo;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.util.List;
import java.util.Optional;

/**
 * Lee el catálogo de productos-service reenviando el JWT del usuario.
 *
 * Autenticación entre servicios: el token del usuario ya trae el scope productos.read (todos los scopes
 * son del mismo app registration api://<client-id>), así que productos-service lo valida completo
 * (firma, emisor, audiencia, expiración y scope) igual que si viniera del Gateway. No hay secreto nuevo.
 *
 * FAIL-OPEN: si productos-service no responde, da error o rechaza el token, devuelve Optional.empty()
 * y las recomendaciones se calculan solo con los eventos (como antes), sin nombre/precio/imagen.
 */
@Slf4j
@Component
public class ProductosClient {

    private final RestClient productosRestClient;

    public ProductosClient(@Qualifier("productosRestClient") RestClient productosRestClient) {
        this.productosRestClient = productosRestClient;
    }

    public Optional<List<ProductoCatalogo>> obtenerCatalogo(String authHeader) {
        if (authHeader == null || authHeader.isBlank()) {
            return Optional.empty();
        }
        try {
            List<ProductoCatalogo> catalogo = productosRestClient.get()
                    .uri("/productos")
                    .header(HttpHeaders.AUTHORIZATION, authHeader)
                    .retrieve()
                    .body(new ParameterizedTypeReference<List<ProductoCatalogo>>() { });
            return Optional.ofNullable(catalogo);
        } catch (Exception e) {
            log.warn("No se pudo leer el catálogo de productos-service (se recomienda solo con eventos): {}",
                    e.getMessage());
            return Optional.empty();
        }
    }
}
