package com.assinafy.sdk.models;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;

import java.util.List;

/** Optional fields used when creating a document from a template. */
@JsonInclude(JsonInclude.Include.NON_NULL)
public final class CreateDocumentFromTemplateOptions {

    /** Creates an empty options object. */
    public CreateDocumentFromTemplateOptions() {}

    private String name;
    @JsonProperty("require_signature_image")
    private Boolean requireSignatureImage;
    @JsonProperty("team_id")
    private String teamId;

    /**
     * Returns the signature image requirement.
     * @return true if required, false if disabled, or null if omitted
     */
    public Boolean getRequireSignatureImage() { return requireSignatureImage; }

    /**
     * Requires a saved signature image before virtual signing.
     * Applies to the assignment created from this template.
     * Digital certificate signers are exempt.
     * @param required true to require an image, false to disable, or null to omit
     * @return this options object
     */
    public CreateDocumentFromTemplateOptions setRequireSignatureImage(Boolean required) {
        requireSignatureImage = required;
        return this;
    }

    /**
     * Returns the destination team.
     * @return team identifier or null
     */
    public String getTeamId() { return teamId; }

    /**
     * Files the generated document under a team.
     * @param value team identifier or null to omit it
     * @return this options object
     */
    public CreateDocumentFromTemplateOptions setTeamId(String value) { teamId = value; return this; }

    private String message;

    @JsonProperty("expires_at")
    private String expiresAt;

    @JsonProperty("editor_fields")
    private List<?> editorFields;

    private List<String> tags;

    /**
     * Returns the optional document name; the template name is used when omitted.
     *
     * @return the optional document name; the template name is used when omitted
     */
    public String getName() { return name; }

    /**
     * Sets title for the generated document.
     *
     * @param name title for the generated document
     * @return this options object
     */
    public CreateDocumentFromTemplateOptions setName(String name) { this.name = name; return this; }

    /**
     * Returns the optional message sent to signers.
     *
     * @return the optional message sent to signers
     */
    public String getMessage() { return message; }

    /**
     * Sets message sent to signers.
     *
     * @param message message sent to signers
     * @return this options object
     */
    public CreateDocumentFromTemplateOptions setMessage(String message) { this.message = message; return this; }

    /**
     * Returns optional ISO 8601 {@code expires_at} value.
     *
     * @return optional ISO 8601 {@code expires_at} value
     */
    public String getExpiresAt() { return expiresAt; }

    /**
     * Sets ISO 8601 assignment expiration serialized as {@code expires_at}.
     *
     * @param expiresAt ISO 8601 assignment expiration serialized as {@code expires_at}
     * @return this options object
     */
    public CreateDocumentFromTemplateOptions setExpiresAt(String expiresAt) { this.expiresAt = expiresAt; return this; }

    /**
     * Returns values serialized as {@code editor_fields}; prefer {@link TemplateEditorField}.
     *
     * @return values serialized as {@code editor_fields}; prefer {@link TemplateEditorField}
     */
    public List<?> getEditorFields() { return editorFields; }

    /**
     * Sets the values baked into editor-role fields.
     *
     * @param editorFields editor field values
     * @return this options object
     */
    public CreateDocumentFromTemplateOptions setEditorFields(List<?> editorFields) {
        this.editorFields = editorFields;
        return this;
    }

    /**
     * Sets strongly typed values for the template's editor-role fields.
     *
     * @param editorFields editor field values
     * @return this options object
     */
    public CreateDocumentFromTemplateOptions setTemplateEditorFields(List<TemplateEditorField> editorFields) {
        return setEditorFields(editorFields);
    }

    /**
     * Returns tag names merged with the template's default document tags.
     *
     * @return tag names merged with the template's default document tags
     */
    public List<String> getTags() { return tags; }

    /**
     * Sets tag names to attach; unknown names are created by the API.
     *
     * @param tags tag names to attach; unknown names are created by the API
     * @return this options object
     */
    public CreateDocumentFromTemplateOptions setTags(List<String> tags) {
        this.tags = tags;
        return this;
    }

    private java.math.BigDecimal maxTotalCredits;

    /**
     * Returns optional non-negative credit ceiling.
     * @return optional non-negative credit ceiling
     */
    public java.math.BigDecimal getMaxTotalCredits() { return maxTotalCredits; }

    /**
     * Sets optional non-negative credit ceiling.
     * @param value optional non-negative credit ceiling
     * @return this payload
     */
    public CreateDocumentFromTemplateOptions setMaxTotalCredits(java.math.BigDecimal value) {
        maxTotalCredits = value; return this;
    }

    private String idempotencyKey;

    /**
     * Returns optional template-scoped creation key, reused only for the same request.
     * @return optional template-scoped creation key, reused only for the same request
     */
    public String getIdempotencyKey() { return idempotencyKey; }

    /**
     * Sets optional template-scoped creation key, reused only for the same request.
     * @param value optional template-scoped creation key, reused only for the same request
     * @return this payload
     */
    public CreateDocumentFromTemplateOptions setIdempotencyKey(String value) {
        idempotencyKey = value; return this;
    }

    @JsonProperty("hide_signers")
    private Boolean hideSigners;

    /**
     * Returns whether signers are hidden from each other.
     * @return true when hidden, false when disabled, or null to omit
     */
    public Boolean getHideSigners() { return hideSigners; }

    /**
     * Hides signers, approvers and copy receivers from each signer. The sender is still named, even when
     * they also sign, and watchers learn who declined. Requires a paid plan and cannot be combined with a {@code DigitalCertificate} signer.
     * @param value true to hide, false to disable, or null to omit
     * @return this payload
     */
    public CreateDocumentFromTemplateOptions setHideSigners(Boolean value) {
        hideSigners = value;
        return this;
    }

    @JsonProperty("hide_signer_count")
    private Boolean hideSignerCount;

    /**
     * Returns whether the number of signers is hidden too.
     * @return true when hidden, false when disabled, or null to omit
     */
    public Boolean getHideSignerCount() { return hideSignerCount; }

    /**
     * Hides how many people sign. The API accepts true only together with {@code hide_signers}.
     * @param value true to hide the number, false to disable, or null to omit
     * @return this payload
     */
    public CreateDocumentFromTemplateOptions setHideSignerCount(Boolean value) {
        hideSignerCount = value;
        return this;
    }
}
