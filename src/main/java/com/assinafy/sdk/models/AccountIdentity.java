package com.assinafy.sdk.models;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * Workspace identity. Null fields are omitted on update.
 * @param id response-only identity identifier
 * @param taxpayerId CPF or CNPJ
 * @param name personal or trading name
 * @param phoneNumber contact number
 * @param email contact address
 * @param municipalInscription municipal registration
 * @param stateInscription state registration
 * @param company legal company name
 * @param address postal address
 * @param createdAt response-only creation time
 * @param updatedAt response-only modification time
 * @param resource response discriminator when present
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record AccountIdentity(
        @JsonProperty(access = JsonProperty.Access.WRITE_ONLY) String id,
        @JsonProperty("taxpayer_id") String taxpayerId,
        String name,
        @JsonProperty("phone_number") String phoneNumber,
        String email,
        @JsonProperty("municipal_inscription") String municipalInscription,
        @JsonProperty("state_inscription") String stateInscription,
        String company,
        Address address,
        @JsonProperty(value = "created_at", access = JsonProperty.Access.WRITE_ONLY) String createdAt,
        @JsonProperty(value = "updated_at", access = JsonProperty.Access.WRITE_ONLY) String updatedAt,
        @JsonProperty(access = JsonProperty.Access.WRITE_ONLY) String resource) {

    /**
     * Creates a workspace identity without a resource discriminator.
     * @param id response-only identity identifier
     * @param taxpayerId CPF or CNPJ
     * @param name personal or trading name
     * @param phoneNumber contact number
     * @param email contact address
     * @param municipalInscription municipal registration
     * @param stateInscription state registration
     * @param company legal company name
     * @param address postal address
     * @param createdAt response-only creation time
     * @param updatedAt response-only modification time
     */
    public AccountIdentity(String id, String taxpayerId, String name, String phoneNumber, String email,
            String municipalInscription, String stateInscription, String company, Address address,
            String createdAt, String updatedAt) {
        this(id, taxpayerId, name, phoneNumber, email, municipalInscription, stateInscription, company,
                address, createdAt, updatedAt, null);
    }

    /**
     * Identity address.
     * @param line1 street
     * @param line2 additional details
     * @param houseNumber street number
     * @param neighborhood neighborhood
     * @param city city
     * @param state state
     * @param postalCode postal code
     */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record Address(String line1, String line2, @JsonProperty("house_number") String houseNumber,
            String neighborhood, String city, String state, @JsonProperty("postal_code") String postalCode) {
        @Override public String toString() { return "Address[redacted]"; }
    }

    @Override public String toString() { return "AccountIdentity[redacted]"; }
}
