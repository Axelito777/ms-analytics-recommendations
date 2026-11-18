package cl.duoc.pedidos360.ms_analytics_recommendations.exception;

/** Token válido pero sin permiso -> 403 */
public class ForbiddenException extends RuntimeException {
    public ForbiddenException(String message) {
        super(message);
    }
}
