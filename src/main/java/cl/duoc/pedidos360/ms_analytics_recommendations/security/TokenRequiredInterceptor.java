package cl.duoc.pedidos360.ms_analytics_recommendations.security;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

/**
 * Todas las rutas /analytics/** exigen un token legible (401 si falta o es ilegible).
 * Los permisos específicos (Admin, mismo usuario) se revisan en el controller.
 */
@Component
@RequiredArgsConstructor
public class TokenRequiredInterceptor implements HandlerInterceptor {

    private final JwtClaims jwtClaims;

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        jwtClaims.validarToken(request.getHeader("Authorization"));
        return true;
    }
}
