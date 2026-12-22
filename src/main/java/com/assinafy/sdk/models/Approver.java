package com.assinafy.sdk.models;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * Workspace contact who must approve a document before signing starts.
 * @param id contact ID distinct from all signers and other approvers
 * @param verificationMethod {@code Email} (default when null) or {@code Whatsapp}
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record Approver(String id, @JsonProperty("verification_method") String verificationMethod) {}
