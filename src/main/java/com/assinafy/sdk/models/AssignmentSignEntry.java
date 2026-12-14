package com.assinafy.sdk.models;

import com.assinafy.sdk.exceptions.ValidationException;

/**
 * One value submitted when completing a collect assignment.
 *
 * @param itemId assignment item identifier
 * @param fieldId field identifier
 * @param pageId document page identifier
 * @param value text or exact choice, or null for an empty optional item
 */
public record AssignmentSignEntry(String itemId, String fieldId, String pageId, String value) {
    /**
     * Validates the three identifiers required by the signing endpoint.
     *
     * @param itemId assignment item identifier
     * @param fieldId field identifier
     * @param pageId document page identifier
     * @param value text or exact choice, or null for an empty optional item
     */
    public AssignmentSignEntry {
        if (itemId == null || itemId.isBlank() || fieldId == null || fieldId.isBlank()
                || pageId == null || pageId.isBlank()) {
            throw new ValidationException("itemId, fieldId, and pageId are required");
        }
    }
}
