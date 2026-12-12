package com.assinafy.sdk.models;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import java.util.List;
import java.util.Map;

/**
 * Workspace plan and remaining allowances; unavailable to third-party OAuth apps.
 *
 * @param plan plan name or null
 * @param documentsRenewalDate next renewal date or null
 * @param balances document and credit balances
 * @param type plan or custom_contract
 * @param features included subscription features
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record AccountUsage(
        @JsonProperty("plan") String plan,
        @JsonProperty("documents_renewal_date") String documentsRenewalDate,
        @JsonProperty("balances") Map<String, Balance> balances,
        String type,
        List<Feature> features) {

    /**
     * Creates a response with the original fields.
     * @param plan plan name or null
     * @param documentsRenewalDate next renewal date or null
     * @param balances document and credit balances
     */
    public AccountUsage(String plan, String documentsRenewalDate, Map<String, Balance> balances) {
        this(plan, documentsRenewalDate, balances, null, null);
    }

    /**
     * An included plan feature.
     * @param id feature identifier
     * @param code feature code
     * @param name display name
     */
    public record Feature(String id, String code, String name) {}
}
