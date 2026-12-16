package com.nammakovai.common.exception;

/**
 * Thrown by services when one input field is wrong in a way that annotations cannot
 * check, e.g. "current password is incorrect". Becomes HTTP 400 with that field named.
 */
public class InvalidFieldException extends RuntimeException {

    private final FieldProblem problem;

    public InvalidFieldException(String field, String message) {
        super(field + " " + message);
        this.problem = new FieldProblem(field, message);
    }

    public FieldProblem getProblem() {
        return problem;
    }
}
