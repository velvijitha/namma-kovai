package com.nammakovai.common.exception;

/** One invalid input field, e.g. {"field": "rating", "message": "must be between 1 and 5"}. */
public record FieldProblem(String field, String message) {
}
