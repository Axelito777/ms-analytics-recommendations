package cl.duoc.pedidos360.ms_analytics_recommendations.config;

/**
 * Peso de cada tipo de evento para calcular el interés en un producto.
 * Comprar pesa más que agregar al carrito, y agregar más que solo mirar.
 * Quitar del carrito resta lo mismo que sumó agregarlo.
 * Son constantes (no properties) porque se usan dentro de las consultas JPQL.
 */
public final class EventWeights {

    public static final int CART_CONFIRMED = 5;
    public static final int ADDED_TO_CART = 3;
    public static final int PRODUCT_VIEWED = 1;
    public static final int REMOVED_FROM_CART = -3;

    private EventWeights() {
    }
}
