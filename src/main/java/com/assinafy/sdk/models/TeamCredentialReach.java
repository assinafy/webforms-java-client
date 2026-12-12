package com.assinafy.sdk.models;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.util.List;

/**
 * Workspace-wide access settings for a member.
 * @param userId member identifier included when adding members
 * @param apiKey whether the member's API key sees every team
 * @param oauthGrants active integration grants
 */
public record TeamCredentialReach(@JsonProperty("user_id") String userId,
        @JsonProperty("api_key") boolean apiKey,
        @JsonProperty("oauth_grants") List<Grant> oauthGrants) {

    /**
     * Access granted to a connected application.
     * @param id grant identifier
     * @param client application name or null
     * @param workspaceWide whether this grant sees every team
     */
    public record Grant(String id, String client, @JsonProperty("workspace_wide") boolean workspaceWide) {}
}
