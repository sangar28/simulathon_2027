package com.simulathon.exception;

/**
 * Thrown when a quiz or question import operation conflicts with current quiz state
 * (e.g. unsafe modification after attempts exist, duplicate import confirmation, duplicate hash).
 */
public class QuizConflictException extends RuntimeException {

    public QuizConflictException(String message) {
        super(message);
    }
}
