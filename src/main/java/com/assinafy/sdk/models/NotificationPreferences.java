package com.assinafy.sdk.models;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;

/** The configurable owner-facing email notification switches. Null fields are omitted on update. */
@JsonIgnoreProperties(ignoreUnknown = true)
@JsonInclude(JsonInclude.Include.NON_NULL)
public final class NotificationPreferences {

    @JsonProperty("DocumentCompleted")
    private Boolean documentCompleted;
    @JsonProperty("SignerDeclined")
    private Boolean signerDeclined;
    @JsonProperty("DocumentCancelled")
    private Boolean documentCancelled;
    @JsonProperty("DocumentAboutToExpire")
    private Boolean documentAboutToExpire;
    @JsonProperty("DocumentExpired")
    private Boolean documentExpired;
    @JsonProperty("DocumentExpirationReset")
    private Boolean documentExpirationReset;
    @JsonProperty("DocumentProcessingFailed")
    private Boolean documentProcessingFailed;
    @JsonProperty("TemplateProcessingFailed")
    private Boolean templateProcessingFailed;
    @JsonProperty("SignerWhatsappFailed")
    private Boolean signerWhatsappFailed;
    @JsonProperty("SignerEmailFailed")
    private Boolean signerEmailFailed;
    @JsonProperty("ContractRenewalNotice")
    private Boolean contractRenewalNotice;
    @JsonProperty("ContractExpiring")
    private Boolean contractExpiring;
    @JsonProperty("ContractExpired")
    private Boolean contractExpired;
    @JsonProperty("ContractRenewed")
    private Boolean contractRenewed;

    /** Creates an empty preference set for either deserialization or a partial update. */
    public NotificationPreferences() {}

    /**
     * Returns wire {@code DocumentCompleted}, or {@code null} when unset.
     *
     * @return wire {@code DocumentCompleted}, or {@code null} when unset
     */
    public Boolean getDocumentCompleted() { return documentCompleted; }
    /**
     * Sets wire {@code DocumentCompleted}; {@code null} omits it.
     *
     * @param value wire {@code DocumentCompleted}; {@code null} omits it
     * @return this payload
     */
    public NotificationPreferences setDocumentCompleted(Boolean value) { documentCompleted = value; return this; }

    /**
     * Returns wire {@code SignerDeclined}, or {@code null} when unset.
     *
     * @return wire {@code SignerDeclined}, or {@code null} when unset
     */
    public Boolean getSignerDeclined() { return signerDeclined; }
    /**
     * Sets wire {@code SignerDeclined}; {@code null} omits it.
     *
     * @param value wire {@code SignerDeclined}; {@code null} omits it
     * @return this payload
     */
    public NotificationPreferences setSignerDeclined(Boolean value) { signerDeclined = value; return this; }

    /**
     * Returns wire {@code DocumentCancelled}, or {@code null} when unset.
     *
     * @return wire {@code DocumentCancelled}, or {@code null} when unset
     */
    public Boolean getDocumentCancelled() { return documentCancelled; }
    /**
     * Sets wire {@code DocumentCancelled}; {@code null} omits it.
     *
     * @param value wire {@code DocumentCancelled}; {@code null} omits it
     * @return this payload
     */
    public NotificationPreferences setDocumentCancelled(Boolean value) { documentCancelled = value; return this; }

    /**
     * Returns wire {@code DocumentAboutToExpire}, or {@code null} when unset.
     *
     * @return wire {@code DocumentAboutToExpire}, or {@code null} when unset
     */
    public Boolean getDocumentAboutToExpire() { return documentAboutToExpire; }
    /**
     * Sets wire {@code DocumentAboutToExpire}; {@code null} omits it.
     *
     * @param value wire {@code DocumentAboutToExpire}; {@code null} omits it
     * @return this payload
     */
    public NotificationPreferences setDocumentAboutToExpire(Boolean value) {
        documentAboutToExpire = value; return this;
    }

    /**
     * Returns wire {@code DocumentExpired}, or {@code null} when unset.
     *
     * @return wire {@code DocumentExpired}, or {@code null} when unset
     */
    public Boolean getDocumentExpired() { return documentExpired; }
    /**
     * Sets wire {@code DocumentExpired}; {@code null} omits it.
     *
     * @param value wire {@code DocumentExpired}; {@code null} omits it
     * @return this payload
     */
    public NotificationPreferences setDocumentExpired(Boolean value) { documentExpired = value; return this; }

    /**
     * Returns wire {@code DocumentExpirationReset}, or {@code null} when unset.
     *
     * @return wire {@code DocumentExpirationReset}, or {@code null} when unset
     */
    public Boolean getDocumentExpirationReset() { return documentExpirationReset; }
    /**
     * Sets wire {@code DocumentExpirationReset}; {@code null} omits it.
     *
     * @param value wire {@code DocumentExpirationReset}; {@code null} omits it
     * @return this payload
     */
    public NotificationPreferences setDocumentExpirationReset(Boolean value) {
        documentExpirationReset = value; return this;
    }

    /**
     * Returns wire {@code DocumentProcessingFailed}, or {@code null} when unset.
     *
     * @return wire {@code DocumentProcessingFailed}, or {@code null} when unset
     */
    public Boolean getDocumentProcessingFailed() { return documentProcessingFailed; }
    /**
     * Sets wire {@code DocumentProcessingFailed}; {@code null} omits it.
     *
     * @param value wire {@code DocumentProcessingFailed}; {@code null} omits it
     * @return this payload
     */
    public NotificationPreferences setDocumentProcessingFailed(Boolean value) {
        documentProcessingFailed = value; return this;
    }

    /**
     * Returns wire {@code TemplateProcessingFailed}, or {@code null} when unset.
     *
     * @return wire {@code TemplateProcessingFailed}, or {@code null} when unset
     */
    public Boolean getTemplateProcessingFailed() { return templateProcessingFailed; }
    /**
     * Sets wire {@code TemplateProcessingFailed}; {@code null} omits it.
     *
     * @param value wire {@code TemplateProcessingFailed}; {@code null} omits it
     * @return this payload
     */
    public NotificationPreferences setTemplateProcessingFailed(Boolean value) {
        templateProcessingFailed = value; return this;
    }

    /**
     * Returns wire {@code SignerWhatsappFailed}, or {@code null} when unset.
     *
     * @return wire {@code SignerWhatsappFailed}, or {@code null} when unset
     */
    public Boolean getSignerWhatsappFailed() { return signerWhatsappFailed; }
    /**
     * Sets wire {@code SignerWhatsappFailed}; {@code null} omits it.
     *
     * @param value wire {@code SignerWhatsappFailed}; {@code null} omits it
     * @return this payload
     */
    public NotificationPreferences setSignerWhatsappFailed(Boolean value) {
        signerWhatsappFailed = value; return this;
    }

    /**
     * Returns the preference for alerts about undeliverable signature request emails.
     * @return whether alerts are enabled, or null when absent
     */
    public Boolean getSignerEmailFailed() { return signerEmailFailed; }

    /**
     * Controls email alerts when a signature request email cannot be delivered.
     * @param value true to enable, false to disable, or null to leave unchanged
     * @return this payload
     */
    public NotificationPreferences setSignerEmailFailed(Boolean value) {
        signerEmailFailed = value;
        return this;
    }

    /**
     * Returns wire {@code ContractRenewalNotice}, or {@code null} when unset.
     *
     * @return wire {@code ContractRenewalNotice}, or {@code null} when unset
     */
    public Boolean getContractRenewalNotice() { return contractRenewalNotice; }

    /**
     * Sets wire {@code ContractRenewalNotice}; {@code null} omits it.
     *
     * @param value wire {@code ContractRenewalNotice}; {@code null} omits it
     * @return this payload
     */
    public NotificationPreferences setContractRenewalNotice(Boolean value) {
        contractRenewalNotice = value; return this;
    }

    /**
     * Returns wire {@code ContractExpiring}, or {@code null} when unset.
     *
     * @return wire {@code ContractExpiring}, or {@code null} when unset
     */
    public Boolean getContractExpiring() { return contractExpiring; }

    /**
     * Sets wire {@code ContractExpiring}; {@code null} omits it.
     *
     * @param value wire {@code ContractExpiring}; {@code null} omits it
     * @return this payload
     */
    public NotificationPreferences setContractExpiring(Boolean value) {
        contractExpiring = value; return this;
    }

    /**
     * Returns wire {@code ContractExpired}, or {@code null} when unset.
     *
     * @return wire {@code ContractExpired}, or {@code null} when unset
     */
    public Boolean getContractExpired() { return contractExpired; }

    /**
     * Sets wire {@code ContractExpired}; {@code null} omits it.
     *
     * @param value wire {@code ContractExpired}; {@code null} omits it
     * @return this payload
     */
    public NotificationPreferences setContractExpired(Boolean value) {
        contractExpired = value; return this;
    }

    /**
     * Returns wire {@code ContractRenewed}, or {@code null} when unset.
     *
     * @return wire {@code ContractRenewed}, or {@code null} when unset
     */
    public Boolean getContractRenewed() { return contractRenewed; }

    /**
     * Sets wire {@code ContractRenewed}; {@code null} omits it.
     *
     * @param value wire {@code ContractRenewed}; {@code null} omits it
     * @return this payload
     */
    public NotificationPreferences setContractRenewed(Boolean value) {
        contractRenewed = value; return this;
    }

    @JsonProperty("PlanLimitNear")
    private Boolean planLimitNear;

    /**
     * Reads {@code PlanLimitNear}.
     * @return email preference for approaching the monthly Free plan limit, or null to omit
     */
    public Boolean getPlanLimitNear() { return planLimitNear; }

    /**
     * Sets {@code PlanLimitNear}.
     * @param value email preference for approaching the monthly Free plan limit, or null to omit
     * @return this payload
     */
    public NotificationPreferences setPlanLimitNear(Boolean value) {
        planLimitNear = value;
        return this;
    }

    @JsonProperty("PlanLimitReached")
    private Boolean planLimitReached;

    /**
     * Reads {@code PlanLimitReached}.
     * @return email preference for reaching the monthly Free plan limit, or null to omit
     */
    public Boolean getPlanLimitReached() { return planLimitReached; }

    /**
     * Sets {@code PlanLimitReached}.
     * @param value email preference for reaching the monthly Free plan limit, or null to omit
     * @return this payload
     */
    public NotificationPreferences setPlanLimitReached(Boolean value) {
        planLimitReached = value;
        return this;
    }
}
