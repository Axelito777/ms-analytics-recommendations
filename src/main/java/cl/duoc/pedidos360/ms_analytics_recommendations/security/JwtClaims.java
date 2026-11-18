package cl.duoc.pedidos360.ms_analytics_recommendations.security;

import cl.duoc.pedidos360.ms_analytics_recommendations.exception.ForbiddenException;
import cl.duoc.pedidos360.ms_analytics_recommendations.exception.UnauthorizedException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;

/**
 * Lee claims del JWT parseando el payload a mano (la firma ya la validó el API Gateway),
 * con el mismo enfoque que extraerClaim de OrderController. Usa Jackson porque "roles" es una lista.
 *  - Sin header o token ilegible -> 401
 *  - Token válido pero sin permiso -> 403
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class JwtClaims {

    public static final String ROL_ADMIN = "Admin";

    private final ObjectMapper objectMapper;

    /** Verifica que haya un token legible (lo usa el interceptor en todas las rutas) */
    public void validarToken(String authHeader) {
        leerPayload(authHeader);
    }

    /** Claim como texto, o null si no existe */
    public String extraerClaim(String authHeader, String claim) {
        JsonNode valor = leerPayload(authHeader).get(claim);
        return (valor != null && valor.isString()) ? valor.asString() : null;
    }

    /** Roles del token; si el claim no existe o no es una lista de textos, lista vacía */
    public List<String> extraerRoles(String authHeader) {
        List<String> roles = new ArrayList<>();
        JsonNode nodo = leerPayload(authHeader).get("roles");
        if (nodo == null) {
            return roles;
        }
        if (nodo.isArray()) {
            for (JsonNode rol : nodo) {
                if (rol.isString()) {
                    roles.add(rol.asString());
                }
            }
        } else if (nodo.isString()) {
            roles.add(nodo.asString());
        }
        return roles;
    }

    public void exigirAdmin(String authHeader) {
        if (!extraerRoles(authHeader).contains(ROL_ADMIN)) {
            throw new ForbiddenException("Se requiere el rol '" + ROL_ADMIN + "'");
        }
    }

    /** El usuario solo puede consultar su propio userId (oid), salvo que sea Admin */
    public void verificarMismoUsuario(String authHeader, String userId) {
        String oid = extraerClaim(authHeader, "oid");
        if (oid == null) {
            throw new UnauthorizedException("El token no contiene el claim 'oid'");
        }
        if (!oid.equals(userId) && !extraerRoles(authHeader).contains(ROL_ADMIN)) {
            throw new ForbiddenException("Solo un Admin puede ver las recomendaciones de otro usuario");
        }
    }

    private JsonNode leerPayload(String authHeader) {
        if (authHeader == null || authHeader.isBlank()) {
            throw new UnauthorizedException("Falta el header Authorization");
        }
        if (!authHeader.startsWith("Bearer ")) {
            throw new UnauthorizedException("El header Authorization debe tener el formato 'Bearer <token>'");
        }
        try {
            String token = authHeader.substring(7).trim();
            String[] partes = token.split("\\.");
            String payload = partes[1];

            int resto = payload.length() % 4;
            if (resto == 2) payload += "==";
            else if (resto == 3) payload += "=";

            String payloadJson = new String(Base64.getUrlDecoder().decode(payload), StandardCharsets.UTF_8);
            JsonNode nodo = objectMapper.readTree(payloadJson);
            if (nodo == null || !nodo.isObject()) {
                throw new IllegalArgumentException("payload no es un objeto JSON");
            }
            return nodo;
        } catch (Exception e) {
            log.warn("No se pudo leer el token: {}", e.getMessage());
            throw new UnauthorizedException("Token JWT ilegible");
        }
    }
}
