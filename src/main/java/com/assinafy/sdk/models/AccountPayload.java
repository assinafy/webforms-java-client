package com.assinafy.sdk.models;

import com.fasterxml.jackson.annotation.JsonAnyGetter;
import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/** Account creation and partial update fields. Only updates accept require_mfa. */
@JsonInclude(JsonInclude.Include.NON_NULL)
public final class AccountPayload {

    private String name;

    private final Map<String, String> colors = new LinkedHashMap<>();

    @JsonProperty("notification_sender_type")
    private String notificationSenderType;

    @JsonProperty("require_mfa")
    private Boolean requireMfa;

    /** Creates an empty payload for a partial account update. */
    public AccountPayload() {}

    /**
     * Creates a payload with the required account name.
     *
     * @param name account display name
     */
    public AccountPayload(String name) {
        this.name = name;
    }

    /**
     * Returns the account display name.
     *
     * @return the account display name
     */
    public String getName() { return name; }

    /**
     * Sets account display name.
     *
     * @param name account display name
     * @return this payload
     */
    public AccountPayload setName(String name) { this.name = name; return this; }

    /**
     * Returns the {@code notification_sender_type}, or {@code null} when omitted.
     *
     * @return the {@code notification_sender_type}, or {@code null} when omitted
     */
    public String getNotificationSenderType() { return notificationSenderType; }

    /**
     * Sets who signers see as the notification sender.
     *
     * @param notificationSenderType {@code User} or {@code Account}
     * @return this payload
     */
    public AccountPayload setNotificationSenderType(String notificationSenderType) {
        this.notificationSenderType = notificationSenderType;
        return this;
    }

    /**
     * Returns the requested login policy.
     * @return true to require MFA, false to disable the requirement, or null to leave it unchanged
     */
    public Boolean getRequireMfa() { return requireMfa; }

    /**
     * Sets the workspace login policy on update. Enabling it requires MFA on the owner's own account.
     * @param requireMfa whether members must use MFA, or null to omit
     * @return this payload
     */
    public AccountPayload setRequireMfa(Boolean requireMfa) { this.requireMfa = requireMfa; return this; }

    /**
     * Returns the brand colors supplied through the setters, keyed by wire name.
     * @return immutable color map, including explicit nulls that clear a color
     */
    @JsonAnyGetter
    @JsonInclude(content = JsonInclude.Include.ALWAYS)
    public Map<String, String> getColors() { return Collections.unmodifiableMap(colors); }

    /**
     * Sets {@code primary_color}. Leave the setter uncalled to keep the stored color.
     * @param value six hexadecimal digits without {@code #}, or null to clear the color
     * @return this payload
     */
    public AccountPayload setPrimaryColor(String value) {
        colors.put("primary_color", value);
        return this;
    }

    /**
     * Sets {@code secondary_color}. Leave the setter uncalled to keep the stored color.
     * @param value six hexadecimal digits without {@code #}, or null to clear the color
     * @return this payload
     */
    public AccountPayload setSecondaryColor(String value) {
        colors.put("secondary_color", value);
        return this;
    }
}
