package com.simulathon.exception;

/**
 * Thrown when a competition phase, quiz configuration, attempt, or shortlisting operation
 * violates domain rules.
 */
public class QuizDomainException extends RuntimeException {

    public QuizDomainException(String message) {
        super(message);
    }
}
