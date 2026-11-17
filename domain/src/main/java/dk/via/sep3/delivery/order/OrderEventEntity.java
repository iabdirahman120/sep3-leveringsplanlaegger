package dk.via.sep3.delivery.order;

import dk.via.sep3.delivery.auth.Actor;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.OffsetDateTime;
import java.util.UUID;

/**
 * Audit-log og tidslinje. Append-only: ingen settere, og den skrives i samme
 * transaktion som statusskiftet, så loggen og ordren aldrig kan være uenige.
 */
@Entity
@Table(name = "order_events")
public class OrderEventEntity {

    @Id
    private UUID id;

    @Column(nullable = false)
    private UUID orderId;

    @Column(nullable = false)
    private UUID actorId;

    // Navnet gemmes som det var, så tidslinjen ikke ændrer sig bagefter.
    @Column(nullable = false)
    private String actorName;

    // Null for hændelsen, der opretter ordren.
    @Enumerated(EnumType.STRING)
    private Status fromStatus;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Status toStatus;

    private String note;

    @Column(nullable = false)
    private OffsetDateTime occurredAt;

    protected OrderEventEntity() {
    }

    public OrderEventEntity(UUID orderId, Status fromStatus, Status toStatus, Actor actor, String note) {
        this.id = UUID.randomUUID();
        this.orderId = orderId;
        this.actorId = actor.userId();
        this.actorName = actor.displayName();
        this.fromStatus = fromStatus;
        this.toStatus = toStatus;
        this.note = note;
        this.occurredAt = OffsetDateTime.now();
    }

    public UUID getId() {
        return id;
    }

    public UUID getOrderId() {
        return orderId;
    }

    public UUID getActorId() {
        return actorId;
    }

    public String getActorName() {
        return actorName;
    }

    public Status getFromStatus() {
        return fromStatus;
    }

    public Status getToStatus() {
        return toStatus;
    }

    public String getNote() {
        return note;
    }

    public OffsetDateTime getOccurredAt() {
        return occurredAt;
    }
}
