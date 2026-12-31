package com.assinafy.sdk.resources;

import com.assinafy.sdk.models.PushPreferences;
import com.assinafy.sdk.exceptions.ValidationException;
import com.assinafy.sdk.models.DocumentStatsRow;
import com.assinafy.sdk.models.NotificationPreferences;
import com.assinafy.sdk.models.User;
import com.assinafy.sdk.models.WorkspaceAccount;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import okhttp3.OkHttpClient;

import java.util.List;
import java.util.Map;

/** Client for authenticated-user profile, notification-preference, and KPI endpoints. */
public final class UserResource extends BaseResource {

    /**
     * Creates an instance.
     *
     * @param httpClient shared HTTP client
     * @param baseUrl API base URL
     */
    public UserResource(OkHttpClient httpClient, String baseUrl) {
        super(httpClient, baseUrl, null);
    }

    /**
     * {@code GET /users/self} — return the authenticated user's full profile and their workspaces. Accepts
     * the {@code {user, accounts}} payload and a direct-user payload.
     *
     * @return authenticated user, or {@code null} for an empty response
     */
    public User getSelf() {
        JsonNode data = httpGet("/users/self", JsonNode.class);
        if (data == null || data.isNull()) return null;
        JsonNode user = data.has("user") ? data.get("user") : data;
        if (user == null || user.isNull()) return null;
        User self = MAPPER.convertValue(user, User.class);
        if (user != data) {
            self.setAccounts(MAPPER.convertValue(data.get("accounts"), new TypeReference<List<WorkspaceAccount>>() {}));
        }
        return self;
    }

    /**
     * {@code GET /users/self/notification-preferences}.
     *
     * @return all owner-facing email notification switches
     */
    public NotificationPreferences getNotificationPreferences() {
        return httpGet("/users/self/notification-preferences", NotificationPreferences.class);
    }

    /**
     * {@code PUT /users/self/notification-preferences} — merge non-null switches and return the complete map.
     * Unknown keys cannot be represented by this typed payload.
     *
     * @param preferences required non-empty partial preference update
     * @return complete preference set after the update
     */
    public NotificationPreferences updateNotificationPreferences(NotificationPreferences preferences) {
        if (preferences == null) throw new ValidationException("Notification preferences are required");
        if (MAPPER.valueToTree(preferences).isEmpty()) {
            throw new ValidationException("At least one notification preference is required");
        }
        return httpPut("/users/self/notification-preferences", preferences, NotificationPreferences.class);
    }

    /**
     * {@code GET /users/self/stats} — return KPIs summed across the user's accounts. Supported query keys are
     * {@code granularity} ({@code monthly|daily}) and {@code month} ({@code YYYY-MM}, required for daily).
     *
     * @param params optional {@code granularity} and {@code month} values
     * @return user-wide document KPI rows, never {@code null}
     */
    public List<DocumentStatsRow> stats(Map<String, String> params) {
        return orEmpty(httpGet("/users/self/stats", params,
                new TypeReference<List<DocumentStatsRow>>() {}));
    }

    /**
     * {@code GET /users/self/stats}.
     * Returns user-wide monthly document KPI rows.
     *
     * @return user-wide monthly document KPI rows
     */
    public List<DocumentStatsRow> stats() { return stats(null); }

    /**
     * {@code GET /users/self/push-preferences}. Unavailable to third-party OAuth applications.
     * @return all personal push switches
     */
    public PushPreferences getPushPreferences() {
        return httpGet("/users/self/push-preferences", PushPreferences.class);
    }

    /**
     * {@code PUT /users/self/push-preferences}. Merges non-null switches; email preferences are separate.
     * @param preferences non-empty partial update
     * @return complete preference set
     */
    public PushPreferences updatePushPreferences(PushPreferences preferences) {
        if (preferences == null || MAPPER.valueToTree(preferences).isEmpty()) {
            throw new ValidationException("At least one push preference is required");
        }
        return httpPut("/users/self/push-preferences", preferences, PushPreferences.class);
    }
}
