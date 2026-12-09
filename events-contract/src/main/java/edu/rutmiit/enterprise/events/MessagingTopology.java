package edu.rutmiit.enterprise.events;

public final class MessagingTopology {
    public static final String DOMAIN_EXCHANGE = "scooters.domain.v1";
    public static final String AUDIT_QUEUE = "scooters.audit.v1";
    public static final String AUDIT_DLQ = "scooters.audit.dlq.v1";
    public static final String AUDIT_ROUTING_PATTERN = "ride.#";

    private MessagingTopology() {
    }
}
