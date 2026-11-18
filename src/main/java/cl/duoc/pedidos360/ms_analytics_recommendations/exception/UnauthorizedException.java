package cl.duoc.pedidos360.ms_analytics_recommendations.exception;

/** Sin token, token ilegible o sin oid -> 401 */
public class UnauthorizedException extends RuntimeException {
    public UnauthorizedException(String message) {
        super(message);
    }
}
