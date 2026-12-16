package dk.via.sep3.delivery.order;

import dk.via.sep3.delivery.user.Role;

import java.util.EnumMap;
import java.util.EnumSet;
import java.util.Map;
import java.util.Set;

/**
 * Overgangstabellen. Den findes kun her, ikke i C# og ikke i klienten.
 *
 * To spørgsmål, to tabeller:
 * 1. Må ordren gå fra A til B? (ALLOWED, uanset hvem der spørger)
 * 2. Hvilke statusser må rollen flytte en ordre til? (ROLE_MAY)
 * En overgang er tilladt for en bruger, når begge siger ja.
 */
public final class StatusMachine {

    private static final Map<Status, EnumSet<Status>> ALLOWED = new EnumMap<>(Status.class);
    private static final Map<Role, EnumSet<Status>> ROLE_MAY = new EnumMap<>(Role.class);

    static {
        ALLOWED.put(Status.PENDING, EnumSet.of(Status.ASSIGNED, Status.CANCELLED));
        ALLOWED.put(Status.ASSIGNED, EnumSet.of(Status.PICKED_UP, Status.PENDING, Status.CANCELLED));
        ALLOWED.put(Status.PICKED_UP, EnumSet.of(Status.IN_TRANSIT, Status.FAILED));
        ALLOWED.put(Status.IN_TRANSIT, EnumSet.of(Status.DELIVERED, Status.FAILED));
        // failed er ikke en sluttilstand: ordren kan planlægges igen
        ALLOWED.put(Status.FAILED, EnumSet.of(Status.ASSIGNED, Status.CANCELLED));
        ALLOWED.put(Status.DELIVERED, EnumSet.noneOf(Status.class));
        ALLOWED.put(Status.CANCELLED, EnumSet.noneOf(Status.class));

        // Disponenten planlægger: tildeler, fjerner chauffør og annullerer.
        ROLE_MAY.put(Role.DISPONENT, EnumSet.of(Status.ASSIGNED, Status.PENDING, Status.CANCELLED));
        // Chaufføren kører: henter, kører, leverer eller melder fejl.
        ROLE_MAY.put(Role.CHAUFFOER, EnumSet.of(Status.PICKED_UP, Status.IN_TRANSIT, Status.DELIVERED, Status.FAILED));
    }

    private StatusMachine() {
    }

    public static Set<Status> allowedFrom(Status from) {
        return EnumSet.copyOf(ALLOWED.get(from));
    }

    public static boolean canTransition(Status from, Status to) {
        return ALLOWED.get(from).contains(to);
    }

    public static boolean roleMay(Role role, Status to) {
        return ROLE_MAY.get(role).contains(to);
    }

    /** Det, knapperne i brugerfladen tegnes ud fra. */
    public static Set<Status> allowedFor(Role role, Status from) {
        EnumSet<Status> result = EnumSet.copyOf(ALLOWED.get(from));
        result.retainAll(ROLE_MAY.get(role));
        return result;
    }
}
