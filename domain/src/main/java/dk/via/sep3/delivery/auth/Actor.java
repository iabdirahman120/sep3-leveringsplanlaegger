package dk.via.sep3.delivery.auth;

import dk.via.sep3.delivery.error.PermissionDeniedException;
import dk.via.sep3.delivery.user.Role;
import dk.via.sep3.delivery.user.UserAccount;

import java.util.UUID;

/**
 * Den bruger, der står bag det aktuelle kald. Bygges af AuthService ud fra
 * sessionen, aldrig ud fra noget C# påstår. Alle servicemetoder tager en Actor,
 * så reglerne for roller og ejerskab kan tjekkes i samme transaktion.
 */
public record Actor(UUID userId, String username, String displayName, Role role, String warehouseId) {

    public static Actor of(UserAccount user) {
        return new Actor(user.getId(), user.getUsername(), user.getDisplayName(), user.getRole(), user.getWarehouseId());
    }

    public boolean isDisponent() {
        return role == Role.DISPONENT;
    }

    public void requireDisponent() {
        if (!isDisponent()) {
            throw new PermissionDeniedException("Kun en disponent må det");
        }
    }
}
