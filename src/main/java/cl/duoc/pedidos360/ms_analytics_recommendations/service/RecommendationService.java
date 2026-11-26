package cl.duoc.pedidos360.ms_analytics_recommendations.service;

import cl.duoc.pedidos360.ms_analytics_recommendations.dto.ProductScoreResponse;
import cl.duoc.pedidos360.ms_analytics_recommendations.dto.ProductoCatalogo;
import cl.duoc.pedidos360.ms_analytics_recommendations.dto.RecommendationResponse;
import cl.duoc.pedidos360.ms_analytics_recommendations.dto.RecommendedProductResponse;
import cl.duoc.pedidos360.ms_analytics_recommendations.repository.UserEventRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Recomendaciones simples y explicables:
 *  0) Candidatos: el catálogo real de productos-service, cada reloj con su popularidad global
 *     (0 si nadie lo ha visto). Si productos-service no responde, los candidatos son solo los
 *     productos conocidos por los eventos (comportamiento anterior, fail-open).
 *  1) Afinidad: sumo el puntaje del usuario en cada producto (cortado en 0) a la categoría y marca
 *     de ese producto, y me quedo con sus 3 categorías y 3 marcas favoritas.
 *  2) Primero los candidatos de esas categorías o marcas, ordenados por popularidad global.
 *     Un producto sin categoría conocida solo puede entrar por su marca.
 *  3) Excluyo lo que el usuario ya compró (CART_CONFIRMED).
 *  4) Devuelvo hasta 5; si faltan, completo con los más populares. Sin historial: solo los más populares.
 * Cada producto sale con nombre, precio, imagen (del catálogo) y el motivo de la recomendación.
 */
@Service
@RequiredArgsConstructor
public class RecommendationService {

    static final int MAX_RECOMENDACIONES = 5;
    static final int TOP_AFINIDAD = 3;

    private final UserEventRepository repository;
    private final ProductScoringService scoringService;
    private final ProductosClient productosClient;

    @Transactional(readOnly = true)
    public RecommendationResponse recomendar(String userId, String authHeader) {
        List<ProductScoreResponse> ranking = scoringService.rankingGlobal();
        Optional<List<ProductoCatalogo>> catalogo = productosClient.obtenerCatalogo(authHeader);
        Map<Long, ProductoCatalogo> catalogoPorId = catalogo
                .map(lista -> lista.stream().collect(Collectors.toMap(ProductoCatalogo::id, Function.identity(), (a, b) -> a)))
                .orElse(Map.of());

        // 0) Candidatos ordenados por popularidad global
        List<ProductScoreResponse> candidatos = catalogo.isPresent()
                ? candidatosDelCatalogo(catalogo.get(), ranking)
                : ranking;
        // Categoría y marca de cada candidato (con catálogo mandan sus datos; un reloj borrado no aporta afinidad)
        Map<Long, ProductScoreResponse> infoPorProducto = candidatos.stream()
                .collect(Collectors.toMap(ProductScoreResponse::productId, Function.identity()));

        // 1) Afinidad del usuario por categoría y por marca
        Map<String, Long> afinidadCategoria = new HashMap<>();
        Map<String, Long> afinidadMarca = new HashMap<>();
        for (UserEventRepository.ProductScore p : repository.puntajeDelUsuarioPorProducto(userId)) {
            long puntaje = ProductScoringService.cortarEnCero(p.getScore());
            ProductScoreResponse info = infoPorProducto.get(p.getProductId());
            if (puntaje == 0 || info == null) {
                continue;
            }
            if (info.category() != null) {
                afinidadCategoria.merge(info.category(), puntaje, Long::sum);
            }
            if (info.brand() != null) {
                afinidadMarca.merge(info.brand(), puntaje, Long::sum);
            }
        }
        List<String> topCategorias = top(afinidadCategoria);
        List<String> topMarcas = top(afinidadMarca);
        boolean conHistorial = !topCategorias.isEmpty() || !topMarcas.isEmpty();

        Set<Long> yaComprados = new HashSet<>(repository.productosConfirmados(userId));
        List<ProductScoreResponse> recomendados = new ArrayList<>();

        // 2) y 3) Candidatos por categoría o marca favorita, más populares primero, sin lo ya comprado
        if (conHistorial) {
            for (ProductScoreResponse p : candidatos) {
                if (recomendados.size() == MAX_RECOMENDACIONES) break;
                if (coincideConGustos(p, topCategorias, topMarcas) && !yaComprados.contains(p.productId())) {
                    recomendados.add(p);
                }
            }
        }

        // 4) Completar con los más populares (sin repetir y sin lo ya comprado)
        for (ProductScoreResponse p : candidatos) {
            if (recomendados.size() == MAX_RECOMENDACIONES) break;
            if (!yaComprados.contains(p.productId()) && !recomendados.contains(p)) {
                recomendados.add(p);
            }
        }

        List<RecommendedProductResponse> productos = recomendados.stream()
                .map(p -> aRespuesta(p, catalogoPorId.get(p.productId()), topCategorias, topMarcas))
                .toList();
        return new RecommendationResponse(userId, conHistorial, topCategorias, topMarcas, productos);
    }

    /** Cada reloj del catálogo con su puntaje global (0 si no tiene eventos), más populares primero */
    private List<ProductScoreResponse> candidatosDelCatalogo(List<ProductoCatalogo> catalogo,
                                                             List<ProductScoreResponse> ranking) {
        Map<Long, Long> puntajeGlobal = ranking.stream()
                .collect(Collectors.toMap(ProductScoreResponse::productId, ProductScoreResponse::score));
        return catalogo.stream()
                .filter(r -> r.id() != null)
                .map(r -> new ProductScoreResponse(r.id(), r.categoria(), r.marca(),
                        puntajeGlobal.getOrDefault(r.id(), 0L)))
                .sorted(ProductScoringService.POR_PUNTAJE)
                .toList();
    }

    private boolean coincideConGustos(ProductScoreResponse p, List<String> topCategorias, List<String> topMarcas) {
        boolean porCategoria = p.category() != null && topCategorias.contains(p.category());
        boolean porMarca = p.brand() != null && topMarcas.contains(p.brand());
        return porCategoria || porMarca;
    }

    /** Une el puntaje con los datos del catálogo (si hay) y agrega el motivo */
    private RecommendedProductResponse aRespuesta(ProductScoreResponse p, ProductoCatalogo reloj,
                                                  List<String> topCategorias, List<String> topMarcas) {
        return new RecommendedProductResponse(
                p.productId(),
                reloj == null ? null : reloj.nombre(),
                reloj == null ? null : reloj.precio(),
                reloj == null ? null : reloj.imagenUrl(),
                p.category(),
                p.brand(),
                p.score(),
                motivo(p, topCategorias, topMarcas));
    }

    /** Texto que ve el usuario bajo la tarjeta */
    static String motivo(ProductScoreResponse p, List<String> topCategorias, List<String> topMarcas) {
        if (p.category() != null && topCategorias.contains(p.category())) {
            return "Porque te interesan los relojes " + p.category();
        }
        if (p.brand() != null && topMarcas.contains(p.brand())) {
            return "Porque te interesa la marca " + p.brand();
        }
        return p.score() > 0 ? "Popular en la tienda" : "Te puede gustar";
    }

    /** Las claves con más puntaje (máximo 3); si empatan, orden alfabético */
    private List<String> top(Map<String, Long> afinidad) {
        return afinidad.entrySet().stream()
                .sorted(Map.Entry.<String, Long>comparingByValue().reversed()
                        .thenComparing(Map.Entry.comparingByKey()))
                .limit(TOP_AFINIDAD)
                .map(Map.Entry::getKey)
                .toList();
    }
}
