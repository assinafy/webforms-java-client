package com.assinafy.sdk.models;

/**
 * Verified participant's role and available transfer.
 * @param role {@code signer} or {@code approver}
 * @param handoff pending scope, or null when transfer is unavailable
 */
public record SignerWorkflow(String role, SignerReplacementPreview handoff) {}
