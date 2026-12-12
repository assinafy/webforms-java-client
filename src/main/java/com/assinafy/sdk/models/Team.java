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
 */
public record Team(String id, String name, String visibility,
        @JsonProperty("member_ids") List<String> memberIds,
        @JsonProperty("created_at") String createdAt,
        @JsonProperty("updated_at") String updatedAt) {

    /**
     * Result of moving a team's contents.
     * @param documents number of documents moved
     * @param envelopes number of envelopes moved
     */
    public record MoveResult(int documents, int envelopes) {}

    /**
     * Result of adding members.
     * @param team updated team
     * @param credentials access settings for added members, empty for OAuth callers
     */
    public record Membership(Team team, List<TeamCredentialReach> credentials) {}
}
