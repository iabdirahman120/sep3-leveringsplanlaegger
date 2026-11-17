package dk.via.sep3.delivery.error;

import dk.via.sep3.delivery.order.Status;

public class InvalidTransitionException extends RuleViolationException {

    public InvalidTransitionException(Status from, Status to) {
        super("Overgangen " + from + " -> " + to + " er ikke tilladt");
    }
}
