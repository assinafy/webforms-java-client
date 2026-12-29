package com.assinafy.sdk.models;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;

import java.math.BigDecimal;
import java.util.List;

/** Documents and signers sent together. An envelope has no signing steps. */
@JsonIgnoreProperties(ignoreUnknown = true)
@JsonInclude(JsonInclude.Include.NON_NULL)
public final class CreateEnvelopePayload {

    @JsonProperty("name")
    private String name;

    @JsonProperty("message")
    private String message;

    @JsonProperty("max_total_credits")
    private BigDecimal maxTotalCredits;

    @JsonProperty("allow_handoff")
    private Boolean allowHandoff;

    @JsonProperty("require_signature_image")
    private Boolean requireSignatureImage;

    @JsonProperty("reminder")
    private String reminder;

    @JsonProperty("signers")
    private List<SignerRef> signers;

    @JsonProperty("documents")
    private List<EnvelopeDocumentPayload> documents;

    /** Creates an empty model. */
    public CreateEnvelopePayload() {}

    /**
     * Returns the signature image requirement.
     * @return true if required, false if disabled, or null if omitted
     */
    public Boolean getRequireSignatureImage() { return requireSignatureImage; }

    /**
     * Requires a saved signature image before virtual signing.
     * Applies to every document, including later additions.
     * Digital certificate signers are exempt.
     * @param required true to require an image, false to disable, or null to omit
     * @return this payload
     */
    public CreateEnvelopePayload setRequireSignatureImage(Boolean required) {
        requireSignatureImage = required;
        return this;
    }

    /**
     * Returns the one-time transfer setting.
     * @return true when enabled, false when disabled, or null to omit
     */
    public Boolean getAllowHandoff() { return allowHandoff; }

    /**
     * Allows eligible verified signers to transfer their pending documents once.
     * @param value true to enable on a paid plan, false to disable, or null to omit
     * @return this payload
     */
    public CreateEnvelopePayload setAllowHandoff(Boolean value) {
        allowHandoff = value;
        return this;
    }

    /**
     * Returns invitation name, 1–255 characters without a less-than sign.
     * @return invitation name, 1–255 characters without a less-than sign
     */
    public String getName() { return name; }

    /**
     * Sets invitation name, 1–255 characters without a less-than sign.
     * @param value invitation name, 1–255 characters without a less-than sign
     * @return this model
     */
    public CreateEnvelopePayload setName(String value) { name = value; return this; }

    /**
     * Returns optional signer message.
     * @return optional signer message
     */
    public String getMessage() { return message; }

    /**
     * Sets optional signer message.
     * @param value optional signer message
     * @return this model
     */
    public CreateEnvelopePayload setMessage(String value) { message = value; return this; }

    /**
     * Returns non-negative spending ceiling.
     * @return non-negative spending ceiling
     */
    public BigDecimal getMaxTotalCredits() { return maxTotalCredits; }

    /**
     * Sets non-negative spending ceiling.
     * @param value non-negative spending ceiling
     * @return this model
     */
    public CreateEnvelopePayload setMaxTotalCredits(BigDecimal value) { maxTotalCredits = value; return this; }

    /**
     * Returns the automatic email reminder cadence.
     * @return {@code daily}, {@code weekly}, or null for no automatic reminders
     */
    public String getReminder() { return reminder; }

    /**
     * Sets the automatic email reminder cadence for the envelope.
     * @param value {@code daily}, {@code weekly}, or null for no automatic reminders
     * @return this model
     */
    public CreateEnvelopePayload setReminder(String value) { reminder = value; return this; }

    /**
     * Returns 1–20 distinct existing signers, without steps.
     * @return 1–20 distinct existing signers, without steps
     */
    public List<SignerRef> getSigners() { return signers; }

    /**
     * Sets 1–20 distinct existing signers, without steps.
     * @param value 1–20 distinct existing signers, without steps
     * @return this model
     */
    public CreateEnvelopePayload setSigners(List<SignerRef> value) { signers = value; return this; }

    /**
     * Returns 1–20 documents in invitation order.
     * @return 1–20 documents in invitation order
     */
    public List<EnvelopeDocumentPayload> getDocuments() { return documents; }

    /**
     * Sets 1–20 documents in invitation order.
     * @param value 1–20 documents in invitation order
     * @return this model
     */
    public CreateEnvelopePayload setDocuments(List<EnvelopeDocumentPayload> value) { documents = value; return this; }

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
    public CreateEnvelopePayload setHideSigners(Boolean value) {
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
    public CreateEnvelopePayload setHideSignerCount(Boolean value) {
        hideSignerCount = value;
        return this;
    }
}
