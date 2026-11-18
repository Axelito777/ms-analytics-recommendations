package cl.duoc.pedidos360.ms_analytics_recommendations.config;

/**
 * Nombres de tópicos y grupos de Kafka (nada de strings sueltos en el código).
 * El tópico lo crea kafka-infra/create-topics.sh; este servicio NO crea tópicos.
 */
public final class KafkaTopics {

    public static final String USER_EVENTS = "user-events";

    /** Grupo de este consumidor */
    public static final String ANALYTICS_GROUP = "analytics-recommendations-group";

    private KafkaTopics() {
    }
}
