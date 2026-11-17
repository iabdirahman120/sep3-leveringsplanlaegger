package dk.via.sep3.delivery.order;

import dk.via.sep3.delivery.error.InvalidTransitionException;
import dk.via.sep3.delivery.user.UserAccount;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OrderColumn;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import org.hibernate.annotations.Check;

import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Entity
@Table(name = "orders")
// Bagstopper i databasen: en leveret ordre uden modtagernavn kan ikke gemmes,
// heller ikke hvis en fejl i Java-koden skulle prøve.
@Check(constraints = "status <> 'DELIVERED' OR received_by IS NOT NULL")
public class DeliveryOrder {

    @Id
    private UUID id;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Status status;

    @Column(nullable = false)
    private String warehouseId;

    @Column(nullable = false)
    private String customerName;

    @Column(nullable = false)
    private String address;

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "order_lines", joinColumns = @JoinColumn(name = "order_id"))
    @OrderColumn(name = "line_no")
    private List<OrderLine> lines = new ArrayList<>();

    // Null når ordren ikke er tildelt.
    @ManyToOne
    @JoinColumn(name = "assigned_driver_id")
    private UserAccount assignedDriver;

    @Column(nullable = false)
    private OffsetDateTime deliveryWindowStart;

    @Column(nullable = false)
    private OffsetDateTime deliveryWindowEnd;

    // Leveringsbevis: hvem tog imod varen.
    private String receivedBy;

    @Column(nullable = false)
    private OffsetDateTime createdAt;

    // Optimistisk låsning. Hibernate tæller op ved hver skrivning og afviser
    // en UPDATE, hvis rækken er ændret siden den blev læst.
    @Version
    private long version;

    protected DeliveryOrder() {
    }

    public DeliveryOrder(String warehouseId, String customerName, String address, List<OrderLine> lines,
                         OffsetDateTime deliveryWindowStart, OffsetDateTime deliveryWindowEnd) {
        this.id = UUID.randomUUID();
        this.status = Status.PENDING;
        this.warehouseId = warehouseId;
        this.customerName = customerName;
        this.address = address;
        this.lines = new ArrayList<>(lines);
        this.deliveryWindowStart = deliveryWindowStart;
        this.deliveryWindowEnd = deliveryWindowEnd;
        this.createdAt = OffsetDateTime.now();
    }

    /** Eneste måde at ændre status på. Tjekker tabellen før der skrives. */
    public void moveTo(Status to) {
        if (!StatusMachine.canTransition(status, to)) {
            throw new InvalidTransitionException(status, to);
        }
        this.status = to;
    }

    public void assignTo(UserAccount driver) {
        moveTo(Status.ASSIGNED);
        this.assignedDriver = driver;
    }

    /** Tilbage til PENDING uden chauffør, fx når chaufføren deaktiveres. */
    public void release() {
        moveTo(Status.PENDING);
        this.assignedDriver = null;
    }

    public void deliver(String receivedBy) {
        moveTo(Status.DELIVERED);
        this.receivedBy = receivedBy;
    }

    public boolean isAssignedTo(UUID userId) {
        return assignedDriver != null && assignedDriver.getId().equals(userId);
    }

    public UUID getId() {
        return id;
    }

    public Status getStatus() {
        return status;
    }

    public String getWarehouseId() {
        return warehouseId;
    }

    public String getCustomerName() {
        return customerName;
    }

    public String getAddress() {
        return address;
    }

    public List<OrderLine> getLines() {
        return List.copyOf(lines);
    }

    public UserAccount getAssignedDriver() {
        return assignedDriver;
    }

    public OffsetDateTime getDeliveryWindowStart() {
        return deliveryWindowStart;
    }

    public OffsetDateTime getDeliveryWindowEnd() {
        return deliveryWindowEnd;
    }

    public String getReceivedBy() {
        return receivedBy;
    }

    public OffsetDateTime getCreatedAt() {
        return createdAt;
    }

    public long getVersion() {
        return version;
    }
}
