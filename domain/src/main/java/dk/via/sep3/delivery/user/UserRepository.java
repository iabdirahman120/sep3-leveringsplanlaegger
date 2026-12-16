package dk.via.sep3.delivery.user;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface UserRepository extends JpaRepository<UserAccount, UUID> {

    Optional<UserAccount> findByUsername(String username);

    List<UserAccount> findAllByRoleOrderByWarehouseIdAscDisplayNameAsc(Role role);
}
