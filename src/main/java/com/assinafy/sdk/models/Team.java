package com.assinafy.sdk.models;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.util.List;

/**
 * Workspace team and its visibility rules.
 * @param id team identifier
 * @param name display name
 * @param visibility team or sender
 * @param memberIds workspace members
 * @param createdAt ISO 8601 creation time
 * @param updatedAt ISO 8601 modification time
 * @param resource response discriminator when present
 */
public record Team(String id, String name, String visibility,
        @JsonProperty("member_ids") List<String> memberIds,
        @JsonProperty("created_at") String createdAt,
        @JsonProperty("updated_at") String updatedAt,
        String resource) {

    /**
     * Creates a team without a resource discriminator.
     * @param id team identifier
     * @param name display name
     * @param visibility team or sender
     * @param memberIds workspace members
     * @param createdAt ISO 8601 creation time
     * @param updatedAt ISO 8601 modification time
     */
    public Team(String id, String name, String visibility, List<String> memberIds, String createdAt,
            String updatedAt) {
        this(id, name, visibility, memberIds, createdAt, updatedAt, null);
    }

    /**
     * Result of moving a team's contents.
     * @param documents number of documents moved
     * @param envelopes number of envelopes moved
     * @param templates number of templates moved
     */
    public record MoveResult(int documents, int envelopes, int templates) {
        /**
         * Creates a result without a template count.
         * @param documents number of documents moved
         * @param envelopes number of envelopes moved
         */
        public MoveResult(int documents, int envelopes) { this(documents, envelopes, 0); }
    }

    /**
     * Result of adding members.
     * @param team updated team
     * @param credentials access settings for added members, empty for OAuth callers
     */
    public record Membership(Team team, List<TeamCredentialReach> credentials) {}
}
