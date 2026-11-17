package dk.via.sep3.delivery.user;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.util.UUID;

/**
 * En bruger. Adgangskoden gemmes kun som BCrypt-hash, aldrig i klartekst.
 * En deaktiveret bruger slettes ikke, så tidslinjen stadig kan vise navnet.
 */
@Entity
@Table(name = "users")
public class UserAccount {

    @Id
    private UUID id;

    @Column(nullable = false, unique = true)
    private String username;

    @Column(nullable = false)
    private String displayName;

    @Column(nullable = false)
    private String passwordHash;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Role role;

    // Chaufførens lager. Null for en disponent, der ser alle lagre.
    private String warehouseId;

    @Column(nullable = false)
    private boolean active;

    protected UserAccount() {
    }

    public UserAccount(String username, String displayName, String passwordHash, Role role, String warehouseId) {
        this.id = UUID.randomUUID();
        this.username = username;
        this.displayName = displayName;
        this.passwordHash = passwordHash;
        this.role = role;
        this.warehouseId = warehouseId;
        this.active = true;
    }

    public void deactivate() {
        this.active = false;
    }

    public UUID getId() {
        return id;
    }

    public String getUsername() {
        return username;
    }

    public String getDisplayName() {
        return displayName;
    }

    public String getPasswordHash() {
        return passwordHash;
    }

    public Role getRole() {
        return role;
    }

    public String getWarehouseId() {
        return warehouseId;
    }

    public boolean isActive() {
        return active;
    }
}
