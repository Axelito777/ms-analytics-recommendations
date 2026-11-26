package cl.duoc.pedidos360.ms_analytics_recommendations.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.math.BigDecimal;

/**
 * Reloj tal como lo entrega GET /productos de productos-service (solo los campos que se usan).
 * Si productos-service agrega campos nuevos, se ignoran.
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record ProductoCatalogo(
        Long id,
        String marca,
        String modelo,
        BigDecimal precio,
        String categoria,
        String imagenUrl) {

    /** "Casio G-Shock": lo que se muestra en la tarjeta */
    public String nombre() {
        return ((marca == null ? "" : marca) + " " + (modelo == null ? "" : modelo)).trim();
    }
}
