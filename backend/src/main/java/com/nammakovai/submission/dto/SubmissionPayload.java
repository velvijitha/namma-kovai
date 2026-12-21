package com.nammakovai.submission.dto;

/**
 * What is stored in the "payload" JSON column.
 *
 * @param name         new listings only
 * @param categoryId   new listings only
 * @param categoryName new listings only; kept so the suggestion still reads well if the category is renamed
 */
public record SubmissionPayload(String message, String evidenceUrl, String name, Long categoryId,
        String categoryName, String area) {
}
