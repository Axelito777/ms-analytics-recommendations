package cl.duoc.pedidos360.ms_analytics_recommendations.service;

import cl.duoc.pedidos360.ms_analytics_recommendations.dto.ProductScoreResponse;
import cl.duoc.pedidos360.ms_analytics_recommendations.dto.RecommendationResponse;
import cl.duoc.pedidos360.ms_analytics_recommendations.repository.UserEventRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Recomendaciones simples y explicables:
 *  1) Afinidad: sumo el puntaje del usuario en cada producto (cortado en 0) a la categoría y marca
 *     de ese producto, y me quedo con sus 3 categorías y 3 marcas favoritas.
 *  2) Candidatos: productos de esas categorías o marcas, ordenados por popularidad global.
 *     Un producto sin categoría conocida solo puede entrar por su marca.
 *  3) Excluyo lo que el usuario ya compró (CART_CONFIRMED).
 *  4) Devuelvo hasta 5; si faltan, completo con los top globales. Sin historial: solo top globales.
 */
@Service
@RequiredArgsConstructor
public class RecommendationService {

    static final int MAX_RECOMENDACIONES = 5;
    static final int TOP_AFINIDAD = 3;

    private final UserEventRepository repository;
    private final ProductScoringService scoringService;

    @Transactional(readOnly = true)
    public RecommendationResponse recomendar(String userId) {
        List<ProductScoreResponse> ranking = scoringService.rankingGlobal();
        Map<Long, ProductScoreResponse> infoPorProducto = ranking.stream()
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
            for (ProductScoreResponse p : ranking) {
                if (recomendados.size() == MAX_RECOMENDACIONES) break;
                boolean porCategoria = p.category() != null && topCategorias.contains(p.category());
                boolean porMarca = p.brand() != null && topMarcas.contains(p.brand());
                if ((porCategoria || porMarca) && !yaComprados.contains(p.productId())) {
                    recomendados.add(p);
                }
            }
        }

        // 4) Completar con los top globales (sin repetir y sin lo ya comprado)
        for (ProductScoreResponse p : ranking) {
            if (recomendados.size() == MAX_RECOMENDACIONES) break;
            if (!yaComprados.contains(p.productId()) && !recomendados.contains(p)) {
                recomendados.add(p);
            }
        }

        return new RecommendationResponse(userId, conHistorial, topCategorias, topMarcas, recomendados);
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
