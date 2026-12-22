package com.assinafy.sdk.models;

import java.math.BigDecimal;
import java.util.List;

/**
 * Scope of a sender replacement or signer handoff.
 * @param documents pending documents in the order required for submission
 * @param channels required contact channels
 * @param credits invitation cost shown to the sender, zero for handoff or an inactive step
 */
public record SignerReplacementPreview(List<Document> documents, List<String> channels, BigDecimal credits) {

    /**
     * Keeps the order and channels shown at preview time.
     * @param documents pending documents in submission order
     * @param channels required contact channels
     * @param credits invitation cost in credits
     */
    public SignerReplacementPreview {
        documents = List.copyOf(documents);
        channels = List.copyOf(channels);
    }

    /**
     * One pending document.
     * @param id document identifier
     * @param name document name
     */
    public record Document(String id, String name) {}

    /**
     * Returns the pending IDs in the order shown to the participant.
     * @return ordered identifiers for the transfer request
     */
    public List<String> documentIds() {
        return documents.stream().map(Document::id).toList();
    }
}
