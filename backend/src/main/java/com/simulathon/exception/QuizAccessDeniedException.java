package com.simulathon.exception;

/**
 * Thrown when an authenticated user attempts a competition or quiz operation
 * outside their eligibility or resource ownership boundaries.
 */
public class QuizAccessDeniedException extends RuntimeException {

    public QuizAccessDeniedException(String message) {
        super(message);
    }
}
