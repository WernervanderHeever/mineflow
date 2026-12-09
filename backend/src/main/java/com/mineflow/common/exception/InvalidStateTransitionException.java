package com.mineflow.common.exception;

public class InvalidStateTransitionException extends ConflictException {

    public InvalidStateTransitionException(String entity, Object from, Object to) {
        super("invalid-state-transition", entity + " cannot move from " + from + " to " + to + ".");
    }
}
