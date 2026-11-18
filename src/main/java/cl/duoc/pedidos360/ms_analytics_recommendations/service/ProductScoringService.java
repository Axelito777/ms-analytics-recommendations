package cl.duoc.pedidos360.ms_analytics_recommendations.service;

import cl.duoc.pedidos360.ms_analytics_recommendations.dto.ProductScoreResponse;
import cl.duoc.pedidos360.ms_analytics_recommendations.repository.UserEventRepository;
import cl.duoc.pedidos360.ms_analytics_recommendations.repository.UserEventRepository.ProductAttribute;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Ranking global de productos: puntaje ponderado de todos los usuarios, cortado en 0,
 * con la última categoría y marca conocidas de cada producto.
 * Lo usan top-products y las recomendaciones.
 */
@Service
@RequiredArgsConstructor
public class ProductScoringService {

    /** Orden: mayor puntaje primero; si empatan, menor productId (para que el resultado sea estable) */
    static final Comparator<ProductScoreResponse> POR_PUNTAJE =
            Comparator.comparingLong(ProductScoreResponse::score).reversed()
                    .thenComparing(ProductScoreResponse::productId);

    private final UserEventRepository repository;

    @Transactional(readOnly = true)
    public List<ProductScoreResponse> rankingGlobal() {
        Map<Long, String> categorias = ultimoValorPorProducto(repository.categoriasRecibidas());
        Map<Long, String> marcas = ultimoValorPorProducto(repository.marcasRecibidas());

        return repository.puntajeGlobalPorProducto().stream()
                .map(p -> new ProductScoreResponse(p.getProductId(),
                        categorias.get(p.getProductId()),
                        marcas.get(p.getProductId()),
                        cortarEnCero(p.getScore())))
                .sorted(POR_PUNTAJE)
                .toList();
    }

    /** Los puntajes negativos (más quitados que agregados) cuentan como 0 */
    static long cortarEnCero(Long score) {
        return score == null ? 0 : Math.max(0, score);
    }

    /** Las filas vienen ordenadas de la más antigua a la más nueva: la última sobrescribe */
    private Map<Long, String> ultimoValorPorProducto(List<ProductAttribute> filas) {
        Map<Long, String> resultado = new HashMap<>();
        for (ProductAttribute fila : filas) {
            resultado.put(fila.getProductId(), fila.getValue());
        }
        return resultado;
    }
}
