package com.assinafy.sdk.models;

import com.assinafy.sdk.exceptions.ValidationException;
import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * A field assigned to a signer within one collect-assignment page entry.
 *
 * @param signerId signer responsible for the value
 * @param fieldId field definition identifier
 * @param displaySettings page-image geometry and presentation metadata
 * @param signAs capacity when a signer has two capacities, otherwise null
 * @param fieldName name shown on this document in place of the definition name, or null
 * @param fieldRequired whether this document needs the value, or null for the definition setting
 */
public record CollectFieldPlacement(
        @JsonProperty("signer_id") String signerId,
        @JsonProperty("field_id") String fieldId,
        @JsonProperty("display_settings") DisplaySettings displaySettings,
        @JsonInclude(JsonInclude.Include.NON_NULL) @JsonProperty("sign_as") String signAs,
        @JsonInclude(JsonInclude.Include.NON_NULL) @JsonProperty("field_name") String fieldName,
        @JsonInclude(JsonInclude.Include.NON_NULL) @JsonProperty("field_required") Boolean fieldRequired) {
    /**
     * Places a field for a signer with one capacity.
     * @param signerId signer identifier
     * @param fieldId field identifier
     * @param displaySettings page-image geometry
     */
    public CollectFieldPlacement(String signerId, String fieldId, DisplaySettings displaySettings) {
        this(signerId, fieldId, displaySettings, null);
    }

    /**
     * Places a field that keeps its definition's name and required setting.
     * @param signerId signer identifier
     * @param fieldId field identifier
     * @param displaySettings page-image geometry
     * @param signAs capacity matching the signer entry, or null
     */
    public CollectFieldPlacement(String signerId, String fieldId, DisplaySettings displaySettings, String signAs) {
        this(signerId, fieldId, displaySettings, signAs, null, null);
    }

    /**
     * Validates the identifiers and geometry required for a collect field.
     *
     * @param signerId signer identifier serialized as {@code signer_id}
     * @param fieldId field identifier serialized as {@code field_id}
     * @param displaySettings geometry serialized as {@code display_settings}
     * @param signAs capacity matching the signer entry, or null
     * @param fieldName document-specific name of at most 255 characters, or null
     * @param fieldRequired document-specific required setting, or null
     */
    public CollectFieldPlacement {
        if (signerId == null || signerId.isBlank() || fieldId == null || fieldId.isBlank()
                || displaySettings == null) {
            throw new ValidationException("signerId, fieldId, and displaySettings are required");
        }
    }
}
