package com.assinafy.sdk.resources;

import com.assinafy.sdk.exceptions.ValidationException;
import com.assinafy.sdk.models.DocumentDetails;
import com.assinafy.sdk.models.DocumentEnvelope;
import com.assinafy.sdk.models.Team;
import com.assinafy.sdk.models.TeamCredentialReach;
import com.assinafy.sdk.models.TemplateDetails;
import com.fasterxml.jackson.core.type.TypeReference;
import okhttp3.OkHttpClient;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Workspace teams, membership, visibility and document filing. */
public final class TeamResource extends BaseResource {

    /**
     * Creates the team client.
     * @param httpClient shared transport
     * @param baseUrl API base URL
     * @param defaultAccountId workspace identifier or null
     */
    public TeamResource(OkHttpClient httpClient, String baseUrl, String defaultAccountId) {
        super(httpClient, baseUrl, defaultAccountId);
    }

    /**
     * {@code GET /accounts/{accountId}/teams}.
     * @param accountId workspace override or null
     * @return teams ordered by name, never null
     */
    public List<Team> list(String accountId) {
        return orEmpty(httpGet(accountPath(accountId) + "/teams", new TypeReference<List<Team>>() {}));
    }

    /**
     * {@code GET /accounts/{accountId}/teams} in the default workspace.
     * @return teams ordered by name, never null
     */
    public List<Team> list() {
        return list(null);
    }

    /**
     * {@code POST /accounts/{accountId}/teams}.
     * @param name team name, at most 64 characters
     * @param visibility team or sender, or null to omit
     * @param accountId workspace override or null
     * @return created team
     */
    public Team create(String name, String visibility, String accountId) {
        return create(name, visibility, null, accountId);
    }

    /**
     * {@code POST /accounts/{accountId}/teams} with an optional {@code Idempotency-Key}.
     * @param name team name, at most 64 characters
     * @param visibility team or sender, or null to omit
     * @param idempotencyKey unique creation key; repeating it returns the first result. Null sends no key
     * @param accountId workspace override or null
     * @return created or existing team
     */
    public Team create(String name, String visibility, String idempotencyKey, String accountId) {
        requireValue(name, "Team name");
        return httpPostIdempotent(accountPath(accountId) + "/teams", fields(name, visibility), Team.class,
                idempotencyKey);
    }

    /**
     * {@code POST /accounts/{accountId}/teams} in the default workspace.
     * @param name team name, at most 64 characters
     * @param visibility team or sender, or null to omit
     * @return created team
     */
    public Team create(String name, String visibility) {
        return create(name, visibility, null);
    }

    /**
     * {@code PUT /accounts/{accountId}/teams/{teamId}}.
     * @param teamId team identifier
     * @param name team name, at most 64 characters, or null to keep
     * @param visibility team or sender, or null to omit
     * @param accountId workspace override or null
     * @return updated team
     */
    public Team update(String teamId, String name, String visibility, String accountId) {
        return httpPut(teamPath(teamId, accountId), fields(name, visibility), Team.class);
    }

    /**
     * {@code PUT /accounts/{accountId}/teams/{teamId}} in the default workspace.
     * @param teamId team identifier
     * @param name team name, at most 64 characters, or null to keep
     * @param visibility team or sender, or null to omit
     * @return updated team
     */
    public Team update(String teamId, String name, String visibility) {
        return update(teamId, name, visibility, null);
    }

    /**
     * {@code DELETE /accounts/{accountId}/teams/{teamId}}.
     * @param teamId team identifier
     * @param destination null to refuse a nonempty team, empty for no team, or another team ID
     * @param accountId workspace override or null
     * @return whether the team was deleted
     */
    public boolean delete(String teamId, String destination, String accountId) {
        if (destination != null && !destination.isEmpty()) requireId(destination, "Destination team ID");
        Map<String, Boolean> result = httpDelete(teamPath(teamId, accountId), new TypeReference<>() {},
                destination == null ? Map.of() : Map.of("team_id", destination));
        return result != null && Boolean.TRUE.equals(result.get("deleted"));
    }

    /**
     * {@code DELETE /accounts/{accountId}/teams/{teamId}} in the default workspace.
     * @param teamId team identifier
     * @param destination null to refuse a nonempty team, empty for no team, or another team ID
     * @return whether the team was deleted
     */
    public boolean delete(String teamId, String destination) {
        return delete(teamId, destination, null);
    }

    /**
     * {@code PUT /accounts/{accountId}/teams/{teamId}/move}.
     * @param teamId team identifier
     * @param destination destination team or null for workspace visibility
     * @param accountId workspace override or null
     * @return counts of documents, envelopes and templates moved
     */
    public Team.MoveResult move(String teamId, String destination, String accountId) {
        return httpPut(teamPath(teamId, accountId) + "/move", filing(destination), Team.MoveResult.class);
    }

    /**
     * {@code PUT /accounts/{accountId}/teams/{teamId}/move} in the default workspace.
     * @param teamId team identifier
     * @param destination destination team or null for workspace visibility
     * @return counts of documents, envelopes and templates moved
     */
    public Team.MoveResult move(String teamId, String destination) {
        return move(teamId, destination, null);
    }

    /**
     * {@code POST /accounts/{accountId}/teams/{teamId}/members}.
     * @param teamId team identifier
     * @param userIds workspace member identifiers
     * @param accountId workspace override or null
     * @return team and credential settings for added members
     */
    public Team.Membership addMembers(String teamId, List<String> userIds, String accountId) {
        if (userIds == null || userIds.isEmpty()) throw new ValidationException("Member IDs are required");
        for (String id : userIds) requireId(id, "User ID");
        return httpPost(teamPath(teamId, accountId) + "/members", Map.of("user_ids", userIds),
                Team.Membership.class);
    }

    /**
     * {@code POST /accounts/{accountId}/teams/{teamId}/members} in the default workspace.
     * @param teamId team identifier
     * @param userIds workspace member identifiers
     * @return team and credential settings for added members
     */
    public Team.Membership addMembers(String teamId, List<String> userIds) {
        return addMembers(teamId, userIds, null);
    }

    /**
     * {@code DELETE /accounts/{accountId}/teams/{teamId}/members/{userId}}.
     * @param teamId team identifier
     * @param userId workspace member identifier
     * @param accountId workspace override or null
     * @return updated team
     */
    public Team removeMember(String teamId, String userId, String accountId) {
        return httpDelete(teamPath(teamId, accountId) + "/members/" + requireId(userId, "User ID"),
                null, Team.class);
    }

    /**
     * {@code DELETE /accounts/{accountId}/teams/{teamId}/members/{userId}} in the default workspace.
     * @param teamId team identifier
     * @param userId workspace member identifier
     * @return updated team
     */
    public Team removeMember(String teamId, String userId) {
        return removeMember(teamId, userId, null);
    }

    /**
     * {@code GET /accounts/{accountId}/members/{userId}/credentials}.
     * @param userId workspace member identifier
     * @param accountId workspace override or null
     * @return member access settings
     */
    public TeamCredentialReach getCredentialReach(String userId, String accountId) {
        return httpGet(reachPath(userId, accountId), TeamCredentialReach.class);
    }

    /**
     * {@code GET /accounts/{accountId}/members/{userId}/credentials} in the default workspace.
     * @param userId workspace member identifier
     * @return member access settings
     */
    public TeamCredentialReach getCredentialReach(String userId) {
        return getCredentialReach(userId, null);
    }

    /**
     * {@code PUT /accounts/{accountId}/members/{userId}/credentials}.
     * @param userId workspace member identifier
     * @param apiKey workspace-wide API key access, or null to leave unchanged
     * @param oauthGrants grant IDs mapped to workspace-wide access, or null to omit
     * @param accountId workspace override or null
     * @return updated member access settings
     */
    public TeamCredentialReach setCredentialReach(String userId, Boolean apiKey,
            Map<String, Boolean> oauthGrants, String accountId) {
        Map<String, Object> body = new LinkedHashMap<>();
        if (apiKey != null) body.put("api_key", apiKey);
        if (oauthGrants != null && !oauthGrants.isEmpty()) {
            oauthGrants.forEach((id, enabled) -> {
                requireId(id, "Grant ID");
                if (enabled == null) throw new ValidationException("Grant access must be true or false");
            });
            body.put("oauth_grants", oauthGrants);
        }
        if (body.isEmpty()) throw new ValidationException("At least one access setting is required");
        return httpPut(reachPath(userId, accountId), body, TeamCredentialReach.class);
    }

    /**
     * {@code PUT /accounts/{accountId}/members/{userId}/credentials} in the default workspace.
     * @param userId workspace member identifier
     * @param apiKey workspace-wide API key access, or null to leave unchanged
     * @param oauthGrants grant IDs mapped to workspace-wide access, or null to omit
     * @return updated member access settings
     */
    public TeamCredentialReach setCredentialReach(String userId, Boolean apiKey,
            Map<String, Boolean> oauthGrants) {
        return setCredentialReach(userId, apiKey, oauthGrants, null);
    }

    /**
     * {@code PUT /documents/{documentId}/team}.
     * @param documentId document identifier
     * @param destination destination team or null for workspace visibility
     * @return filed document
     */
    public DocumentDetails moveDocument(String documentId, String destination) {
        return httpPut("/documents/" + requireId(documentId, "Document ID") + "/team",
                filing(destination), DocumentDetails.class);
    }

    /**
     * {@code PUT /accounts/{accountId}/envelopes/{envelopeId}/team}.
     * @param envelopeId envelope identifier
     * @param destination destination team or null for workspace visibility
     * @param accountId workspace override or null
     * @return filed envelope
     */
    public DocumentEnvelope moveEnvelope(String envelopeId, String destination, String accountId) {
        return httpPut(accountPath(accountId) + "/envelopes/" + requireId(envelopeId, "Envelope ID") + "/team",
                filing(destination), DocumentEnvelope.class);
    }

    /**
     * {@code PUT /accounts/{accountId}/envelopes/{envelopeId}/team} in the default workspace.
     * @param envelopeId envelope identifier
     * @param destination destination team or null for workspace visibility
     * @return filed envelope
     */
    public DocumentEnvelope moveEnvelope(String envelopeId, String destination) {
        return moveEnvelope(envelopeId, destination, null);
    }

    /**
     * {@code PUT /accounts/{accountId}/templates/{templateId}/team}. Only future documents inherit the move.
     * @param templateId template identifier
     * @param destination destination team, or null or empty for workspace visibility (owners only)
     * @param accountId workspace override or null
     * @return updated template
     */
    public TemplateDetails moveTemplate(String templateId, String destination, String accountId) {
        return httpPut(accountPath(accountId) + "/templates/" + requireId(templateId, "Template ID") + "/team",
                filing("".equals(destination) ? null : destination), TemplateDetails.class);
    }

    /**
     * {@code PUT /accounts/{accountId}/templates/{templateId}/team} in the default workspace.
     * @param templateId template identifier
     * @param destination destination team, or null or empty for workspace visibility (owners only)
     * @return updated template
     */
    public TemplateDetails moveTemplate(String templateId, String destination) {
        return moveTemplate(templateId, destination, null);
    }

    private String teamPath(String teamId, String accountId) {
        return accountPath(accountId) + "/teams/" + requireId(teamId, "Team ID");
    }

    private String reachPath(String userId, String accountId) {
        return accountPath(accountId) + "/members/" + requireId(userId, "User ID") + "/credentials";
    }

    private Map<String, String> filing(String destination) {
        if (destination != null) requireId(destination, "Destination team ID");
        return Collections.singletonMap("team_id", destination);
    }

    private static Map<String, String> fields(String name, String visibility) {
        Map<String, String> fields = new LinkedHashMap<>();
        if (name != null) {
            requireValue(name, "Team name");
            if (name.codePointCount(0, name.length()) > 64) {
                throw new ValidationException("Team name must be at most 64 characters");
            }
            fields.put("name", name);
        }
        if (visibility != null) {
            if (!"team".equals(visibility) && !"sender".equals(visibility)) {
                throw new ValidationException("Visibility must be team or sender");
            }
            fields.put("visibility", visibility);
        }
        if (fields.isEmpty()) throw new ValidationException("Team name or visibility is required");
        return fields;
    }
}
