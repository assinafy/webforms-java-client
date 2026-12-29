package com.assinafy.sdk.models;

import java.util.Arrays;
import java.util.List;

/**
 * Options for creating an assignment (or estimating its cost). This is a builder-style holder; the resource
 * serializes it into the wire body ({@code method}, {@code signers[]}, {@code message}, {@code expires_at},
 * {@code copy_receiver_ids}, {@code reminder}, {@code require_scroll_to_end}, {@code require_signature_image},
 * {@code max_total_credits}, {@code entries}, {@code approvers}, {@code allow_handoff}, {@code hide_signers},
 * {@code hide_signer_count}) itself.
 */
public final class CreateAssignmentPayload {

    /** Creates an empty assignment payload. */
    public CreateAssignmentPayload() {}

    private String method;
    private List<SignerRef> signers;
    private List<String> signerIds;
    private String message;
    private String expiresAt;
    private List<String> copyReceivers;
    private String reminder;
    private Boolean requireScrollToEnd;
    private Boolean requireSignatureImage;
    private Boolean allowHandoff;
    private List<Approver> approvers;
    private List<?> entries;

    /**
     * Returns the signature image requirement.
     * @return true if required, false if disabled, or null if omitted
     */
    public Boolean getRequireSignatureImage() { return requireSignatureImage; }

    /**
     * Requires a saved signature image before virtual signing.
     * Applies to immediate and scheduled virtual assignments.
     * Digital certificate signers are exempt.
     * @param required true to require an image, false to disable, or null to omit
     * @return this payload
     */
    public CreateAssignmentPayload setRequireSignatureImage(Boolean required) {
        requireSignatureImage = required;
        return this;
    }

    /**
     * Returns contacts who must approve before the first signing step.
     * @return approvers, or null if omitted
     */
    public List<Approver> getApprovers() { return approvers; }

    /**
     * Requires approval from every listed contact before signing can start.
     * @param approvers distinct workspace contacts who do not sign this document
     * @return this payload
     */
    public CreateAssignmentPayload setApprovers(List<Approver> approvers) {
        this.approvers = approvers;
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
    public CreateAssignmentPayload setAllowHandoff(Boolean value) {
        allowHandoff = value;
        return this;
    }

    /**
     * Returns {@code virtual}, {@code collect}, or {@code null} for the default {@code virtual}.
     *
     * @return {@code virtual}, {@code collect}, or {@code null} for the default {@code virtual}
     */
    public String getMethod() { return method; }

    /**
     * Sets assignment method: {@code virtual} or {@code collect}.
     *
     * @param method assignment method: {@code virtual} or {@code collect}
     * @return this payload
     */
    public CreateAssignmentPayload setMethod(String method) { this.method = method; return this; }

    /**
     * Returns structured signer references, or {@code null} when plain signer IDs are set.
     *
     * @return structured signer references, or {@code null} when plain signer IDs are set
     */
    public List<SignerRef> getSigners() { return signers; }

    /**
     * Sets structured {@code signers} and clears values set through {@link #setSignerIds(List)}.
     *
     * @param signers signer references
     * @return this payload
     */
    public CreateAssignmentPayload setSigners(List<SignerRef> signers) {
        this.signers = signers;
        this.signerIds = null;
        return this;
    }

    /**
     * Converts signer identifiers to {@link SignerRef} values.
     *
     * @param ids signer identifiers
     * @return this payload
     */
    public CreateAssignmentPayload setSignerStrings(List<String> ids) {
        return setSigners(ids == null ? null : ids.stream().map(SignerRef::of).toList());
    }

    /**
     * Converts signer identifiers to {@link SignerRef} values.
     *
     * @param ids signer identifiers
     * @return this payload
     */
    public CreateAssignmentPayload setSignerStrings(String... ids) {
        return setSignerStrings(ids == null ? null : Arrays.asList(ids));
    }

    /**
     * Returns plain signer IDs, or {@code null} when structured signer references are set.
     *
     * @return plain signer IDs, or {@code null} when structured signer references are set
     */
    public List<String> getSignerIds() { return signerIds; }

    /**
     * Sets plain signer IDs and clears values set through {@link #setSigners(List)}.
     *
     * @param signerIds signer identifiers
     * @return this payload
     */
    public CreateAssignmentPayload setSignerIds(List<String> signerIds) {
        this.signerIds = signerIds;
        this.signers = null;
        return this;
    }

    /**
     * Returns the optional signer message.
     *
     * @return the optional signer message
     */
    public String getMessage() { return message; }

    /**
     * Sets message sent to signers.
     *
     * @param message message sent to signers
     * @return this payload
     */
    public CreateAssignmentPayload setMessage(String message) { this.message = message; return this; }

    /**
     * Returns optional ISO 8601 {@code expires_at} value.
     *
     * @return optional ISO 8601 {@code expires_at} value
     */
    public String getExpiresAt() { return expiresAt; }

    /**
     * Sets ISO 8601 expiration serialized as {@code expires_at}.
     *
     * @param expiresAt ISO 8601 expiration serialized as {@code expires_at}
     * @return this payload
     */
    public CreateAssignmentPayload setExpiresAt(String expiresAt) { this.expiresAt = expiresAt; return this; }

    /**
     * Returns optional signer IDs serialized as {@code copy_receiver_ids}.
     *
     * @return optional signer IDs serialized as {@code copy_receiver_ids}
     */
    public List<String> getCopyReceivers() { return copyReceivers; }

    /**
     * Sets signer IDs that receive completed-document copies.
     *
     * @param copyReceivers signer IDs that receive completed-document copies
     * @return this payload
     */
    public CreateAssignmentPayload setCopyReceivers(List<String> copyReceivers) { this.copyReceivers = copyReceivers; return this; }

    /**
     * Returns the automatic email reminder cadence.
     *
     * @return {@code daily}, {@code weekly}, or null for no automatic reminders
     */
    public String getReminder() { return reminder; }

    /**
     * Sets the automatic email reminder cadence.
     *
     * @param reminder {@code daily}, {@code weekly}, or null for no automatic reminders
     * @return this payload
     */
    public CreateAssignmentPayload setReminder(String reminder) { this.reminder = reminder; return this; }

    /**
     * Returns the scroll requirement for this assignment.
     * @return whether each signer must reach the end, or null to omit
     */
    public Boolean getRequireScrollToEnd() { return requireScrollToEnd; }

    /**
     * Requires each signing page to report reaching the end before signing.
     * @param required true to require scrolling, false to disable, or null to omit
     * @return this payload
     */
    public CreateAssignmentPayload setRequireScrollToEnd(Boolean required) {
        requireScrollToEnd = required;
        return this;
    }

    /**
     * Returns collect page entries; prefer {@link CollectAssignmentEntry} over raw maps.
     *
     * @return collect page entries; prefer {@link CollectAssignmentEntry} over raw maps
     */
    public List<?> getEntries() { return entries; }

    /**
     * Sets collect page entries, normally a {@code List<CollectAssignmentEntry>}.
     *
     * @param entries collect page entries
     * @return this payload
     */
    public CreateAssignmentPayload setEntries(List<?> entries) { this.entries = entries; return this; }

    /**
     * Sets strongly typed collect-assignment page entries.
     *
     * @param entries collect page entries
     * @return this payload
     */
    public CreateAssignmentPayload setCollectEntries(List<CollectAssignmentEntry> entries) {
        return setEntries(entries);
    }

    /**
     * Resolves either structured references or plain signer IDs into the wire-ready signer list.
     *
     * @return signer references, or an empty list when none are configured
     */
    public List<SignerRef> resolveSignerRefs() {
        if (signers != null && !signers.isEmpty()) {
            return signers;
        }
        if (signerIds != null && !signerIds.isEmpty()) {
            return signerIds.stream().map(SignerRef::of).toList();
        }
        return List.of();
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
    public CreateAssignmentPayload setMaxTotalCredits(java.math.BigDecimal value) {
        maxTotalCredits = value; return this;
    }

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
    public CreateAssignmentPayload setHideSigners(Boolean value) {
        hideSigners = value;
        return this;
    }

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
    public CreateAssignmentPayload setHideSignerCount(Boolean value) {
        hideSignerCount = value;
        return this;
    }
}
