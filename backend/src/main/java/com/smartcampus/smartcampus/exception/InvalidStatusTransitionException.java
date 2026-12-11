package com.smartcampus.smartcampus.exception;

public class InvalidStatusTransitionException extends RuntimeException {
    public InvalidStatusTransitionException(String from, String to) {
        super("Transition de statut interdite : " + from + " → " + to);
    }
}
