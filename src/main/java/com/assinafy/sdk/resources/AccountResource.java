package com.assinafy.sdk.resources;

import com.assinafy.sdk.exceptions.ValidationException;
import com.assinafy.sdk.models.AccountIdentity;
import com.assinafy.sdk.models.AccountLogo;
import com.assinafy.sdk.models.AccountPayload;
import com.assinafy.sdk.models.AccountTheme;
import com.assinafy.sdk.models.AccountUsage;
import com.assinafy.sdk.models.DocumentRetention;
import com.assinafy.sdk.models.DocumentRetentionSetting;
import com.assinafy.sdk.models.DocumentStatsRow;
import com.assinafy.sdk.models.HiddenDocument;
import com.assinafy.sdk.models.NotificationPolicy;
import com.assinafy.sdk.models.PaginatedResult;
import com.assinafy.sdk.models.WorkspaceAccount;
import com.fasterxml.jackson.core.type.TypeReference;
import okhttp3.MediaType;
import okhttp3.MultipartBody;
import okhttp3.OkHttpClient;
import okhttp3.RequestBody;

import java.net.URLConnection;
import java.util.List;
import java.util.Map;

/** Client for the account, branding, logo, and account KPI endpoints. */
public final class AccountResource extends BaseResource {

    /**
     * Creates an instance.
     *
     * @param httpClient shared HTTP client
     * @param baseUrl API base URL
     * @param defaultAccountId default account identifier, or {@code null}
     */
    public AccountResource(OkHttpClient httpClient, String baseUrl, String defaultAccountId) {
        super(httpClient, baseUrl, defaultAccountId);
    }

    /**
     * {@code GET /accounts} — returns every workspace the authenticated user belongs to.
     *
     * @return workspace accounts, never {@code null}
     */
    public List<WorkspaceAccount> list() {
        return orEmpty(httpGet("/accounts", new TypeReference<List<WorkspaceAccount>>() {}));
    }

    /**
     * {@code POST /accounts} with {@code {name, primary_color?, secondary_color?,
     * notification_sender_type?}}.
     *
     * @param payload required account fields
     * @return created workspace
     */
    public WorkspaceAccount create(AccountPayload payload) {
        return create(payload, null);
    }

    /**
     * {@code POST /accounts} with an optional {@code Idempotency-Key}.
     *
     * @param payload required account fields
     * @param idempotencyKey unique creation key; repeating it returns the first result. Null sends no key
     * @return created or existing workspace
     */
    public WorkspaceAccount create(AccountPayload payload, String idempotencyKey) {
        validatePayload(payload, true);
        return httpPostIdempotent("/accounts", payload, WorkspaceAccount.class, idempotencyKey);
    }

    /**
     * {@code GET /accounts/{accountId}}.
     *
     * @param accountId account override, or {@code null} for the client default
     * @return selected workspace
     */
    public WorkspaceAccount get(String accountId) {
        return get(null, accountId);
    }

    /**
     * {@code GET /accounts/{accountId}} with expansions.
     * @param params optional expand=signing_features
     * @param accountId workspace override, or null
     * @return workspace and requested capabilities
     */
    public WorkspaceAccount get(Map<String, String> params, String accountId) {
        return httpGet(accountPath(accountId), params, WorkspaceAccount.class);
    }

    /**
     * {@code GET /accounts/{accountId}}.
     * Returns default workspace.
     *
     * @return default workspace
     */
    public WorkspaceAccount get() { return get(null); }

    /**
     * {@code PUT /accounts/{accountId}} with supplied account fields.
     *
     * @param payload required fields to update
     * @param accountId account override, or {@code null} for the client default
     * @return updated workspace
     */
    public WorkspaceAccount update(AccountPayload payload, String accountId) {
        validatePayload(payload, false);
        return httpPut(accountPath(accountId), payload, WorkspaceAccount.class);
    }

    /**
     * {@code PUT /accounts/{accountId}}.
     * Returns updated default workspace.
     *
     * @param payload required fields to update
     * @return updated default workspace
     */
    public WorkspaceAccount update(AccountPayload payload) { return update(payload, null); }

    /**
     * {@code DELETE /accounts/{accountId}} with {@code {force}} — permanently delete a workspace. With
     * {@code force=true}, the API first cancels any active paid subscription.
     *
     * @param force whether to cancel an active subscription first
     * @param accountId account override, or {@code null} for the client default
     */
    public void delete(boolean force, String accountId) {
        httpDeleteBody(accountPath(accountId), Map.of("force", force));
    }

    /**
     * {@code DELETE /accounts/{accountId}}.
     * Deletes the selected resource.
     *
     * @param force whether to cancel an active subscription first
     */
    public void delete(boolean force) { delete(force, null); }

    /**
     * {@code GET /accounts/{accountId}/theme}.
     *
     * @param accountId account override, or {@code null} for the client default
     * @return account name, colors, and logo URL
     */
    public AccountTheme getTheme(String accountId) {
        return httpGet(accountPath(accountId) + "/theme", AccountTheme.class);
    }

    /**
     * {@code GET /accounts/{accountId}/theme}.
     * Returns default account's theme.
     *
     * @return default account's theme
     */
    public AccountTheme getTheme() { return getTheme(null); }

    /**
     * {@code GET /accounts/{accountId}/logo}.
     *
     * @param accountId account override, or {@code null} for the client default
     * @return current logo image bytes
     */
    public byte[] downloadLogo(String accountId) {
        return httpGetBinary(accountPath(accountId) + "/logo");
    }

    /**
     * {@code GET /accounts/{accountId}/logo}.
     * Returns default account's logo image bytes.
     *
     * @return default account's logo image bytes
     */
    public byte[] downloadLogo() { return downloadLogo(null); }

    /**
     * {@code POST /accounts/{accountId}/logo} — upload/replace the logo as multipart field {@code file}.
     * The content type is inferred from {@code fileName}, falling back to {@code application/octet-stream}.
     *
     * @param bytes required image bytes
     * @param fileName required source filename used for content-type detection
     * @param accountId account override, or {@code null} for the client default
     */
    public void uploadLogo(byte[] bytes, String fileName, String accountId) {
        uploadLogoWithMetadata(bytes, fileName, accountId);
    }

    /**
     * {@code POST /accounts/{accountId}/logo} with the image in multipart field {@code file}.
     * @param bytes required image bytes
     * @param fileName source filename used to infer the content type
     * @param accountId workspace override or null
     * @return stored logo metadata, or null for a response without data
     */
    public AccountLogo uploadLogoWithMetadata(byte[] bytes, String fileName, String accountId) {
        if (bytes == null || bytes.length == 0) throw new ValidationException("Logo bytes are required");
        if (fileName == null || fileName.isBlank()) throw new ValidationException("Logo file name is required");
        String guessedType = URLConnection.guessContentTypeFromName(fileName);
        MediaType type = MediaType.get(guessedType != null ? guessedType : "application/octet-stream");
        RequestBody multipart = new MultipartBody.Builder()
                .setType(MultipartBody.FORM)
                .addFormDataPart("file", fileName, RequestBody.create(bytes, type))
                .build();
        return httpPost(accountPath(accountId) + "/logo", multipart, AccountLogo.class);
    }

    /**
     * {@code POST /accounts/{accountId}/logo} in the default workspace.
     * @param bytes required image bytes
     * @param fileName source filename used to infer the content type
     * @return stored logo metadata, or null for a response without data
     */
    public AccountLogo uploadLogoWithMetadata(byte[] bytes, String fileName) {
        return uploadLogoWithMetadata(bytes, fileName, null);
    }

    /**
     * {@code POST /accounts/{accountId}/logo}.
     * Uploads the supplied logo.
     *
     * @param bytes required image bytes
     * @param fileName required source filename
     */
    public void uploadLogo(byte[] bytes, String fileName) { uploadLogo(bytes, fileName, null); }

    /**
     * {@code DELETE /accounts/{accountId}/logo}.
     *
     * @param accountId account override, or {@code null} for the client default
     */
    public void deleteLogo(String accountId) {
        httpDelete(accountPath(accountId) + "/logo");
    }

    /** {@code DELETE /accounts/{accountId}/logo}. Removes the default account's current logo. */
    public void deleteLogo() { deleteLogo(null); }

    /**
     * {@code GET /accounts/{accountId}/stats} — return monthly/daily KPI rows. Supported query keys are
     * {@code granularity} ({@code monthly|daily}) and {@code month} ({@code YYYY-MM}, required for daily).
     *
     * @param params optional {@code granularity} and {@code month} query values
     * @param accountId account override, or {@code null} for the client default
     * @return document KPI rows, never {@code null}
     */
    public List<DocumentStatsRow> stats(Map<String, String> params, String accountId) {
        return orEmpty(httpGet(accountPath(accountId) + "/stats", params,
                new TypeReference<List<DocumentStatsRow>>() {}));
    }

    /**
     * {@code GET /accounts/{accountId}/stats}.
     * Returns default account's KPI rows.
     *
     * @param params optional statistics query values
     * @return default account's KPI rows
     */
    public List<DocumentStatsRow> stats(Map<String, String> params) { return stats(params, null); }

    /**
     * {@code GET /accounts/{accountId}/stats}.
     * Returns default account's monthly KPI rows.
     *
     * @return default account's monthly KPI rows
     */
    public List<DocumentStatsRow> stats() { return stats(null, null); }

    private void validatePayload(AccountPayload payload, boolean creating) {
        if (payload == null) throw new ValidationException("Account payload is required");
        if (creating && (payload.getName() == null || payload.getName().isBlank())) {
            throw new ValidationException("Account name is required");
        }
        if (payload.getName() != null && payload.getName().isBlank()) {
            throw new ValidationException("Account name cannot be blank");
        }
        String sender = payload.getNotificationSenderType();
        if (sender != null && !"User".equals(sender) && !"Account".equals(sender)) {
            throw new ValidationException("Notification sender type must be 'User' or 'Account'");
        }
        if (creating && payload.getRequireMfa() != null) {
            throw new ValidationException("require_mfa is only available on account updates");
        }
        if (!creating && payload.getName() == null && sender == null && payload.getRequireMfa() == null
                && payload.getColors().isEmpty()) {
            throw new ValidationException("At least one account attribute is required");
        }
    }

    /**
     * {@code GET /accounts/{accountId}/usage}. Not available to third-party OAuth applications.
     * @param accountId workspace override, or null
     * @return plan, balances and document renewal date
     */
    public AccountUsage usage(String accountId) {
        return httpGet(accountPath(accountId) + "/usage", AccountUsage.class);
    }

    /**
     * {@code GET /accounts/{accountId}/usage} in the default workspace.
     * @return plan and balances
     */
    public AccountUsage usage() { return usage(null); }

    /**
     * {@code GET /accounts/{accountId}/notification-policy}. Not available to third-party OAuth apps.
     * @param accountId workspace override, or null
     * @return complete workspace policy
     */
    public NotificationPolicy getNotificationPolicy(String accountId) {
        return httpGet(accountPath(accountId) + "/notification-policy", NotificationPolicy.class);
    }

    /**
     * {@code GET /accounts/{accountId}/notification-policy} in the default workspace.
     * @return complete workspace policy
     */
    public NotificationPolicy getNotificationPolicy() { return getNotificationPolicy(null); }

    /**
     * {@code PUT /accounts/{accountId}/notification-policy}. Owners only; merges supplied switches.
     * Identity-review email is always sent even when its event switch is false.
     * @param policy non-empty event switches and/or owners_receive_all
     * @param accountId workspace override, or null
     * @return complete updated policy
     */
    public NotificationPolicy updateNotificationPolicy(NotificationPolicy policy, String accountId) {
        if (policy == null || (policy.getOwnersReceiveAll() == null
                && (policy.getEvents() == null || policy.getEvents().isEmpty()))) {
            throw new ValidationException("At least one notification policy setting is required");
        }
        if (policy.getEvents() != null && policy.getEvents().entrySet().stream()
                .anyMatch(e -> e.getKey() == null || e.getKey().isBlank() || e.getValue() == null)) {
            throw new ValidationException("Notification policy events require names and boolean values");
        }
        return httpPut(accountPath(accountId) + "/notification-policy", policy,
                NotificationPolicy.class);
    }

    /**
     * {@code PUT /accounts/{accountId}/notification-policy} in the default workspace.
     * @param policy partial policy update
     * @return complete updated policy
     */
    public NotificationPolicy updateNotificationPolicy(NotificationPolicy policy) {
        return updateNotificationPolicy(policy, null);
    }

    /**
     * {@code GET /accounts/{accountId}/customer}.
     * @param accountId workspace override or null
     * @return workspace identity, with null fields before setup
     */
    public AccountIdentity getIdentity(String accountId) {
        return httpGet(accountPath(accountId) + "/customer", AccountIdentity.class);
    }

    /**
     * {@code GET /accounts/{accountId}/customer} in the default workspace.
     * @return workspace identity, with null fields before setup
     */
    public AccountIdentity getIdentity() {
        return getIdentity(null);
    }

    /**
     * {@code PUT /accounts/{accountId}/customer}.
     * @param identity identity fields to save, omitting null values
     * @param accountId workspace override or null
     * @return saved identity
     */
    public AccountIdentity updateIdentity(AccountIdentity identity, String accountId) {
        if (identity == null) throw new ValidationException("Account identity is required");
        if (identity.email() != null) requireEmail(identity.email(), "Identity email");
        return httpPut(accountPath(accountId) + "/customer", identity, AccountIdentity.class);
    }

    /**
     * {@code PUT /accounts/{accountId}/customer} in the default workspace.
     * @param identity identity fields to save, omitting null values
     * @return saved identity
     */
    public AccountIdentity updateIdentity(AccountIdentity identity) {
        return updateIdentity(identity, null);
    }

    private String retentionPath(String accountId) {
        return accountPath(accountId) + "/document-retention";
    }

    /**
     * {@code GET /accounts/{accountId}/document-retention}. Requires an eligible workspace owner.
     * @param accountId workspace override, or null
     * @return current retention period
     */
    public DocumentRetentionSetting getDocumentRetention(String accountId) {
        return httpGet(retentionPath(accountId), DocumentRetentionSetting.class);
    }

    /**
     * {@code GET /accounts/{accountId}/document-retention} for the default workspace.
     * @return current retention period
     */
    public DocumentRetentionSetting getDocumentRetention() { return getDocumentRetention(null); }

    /**
     * {@code PUT /accounts/{accountId}/document-retention}. Applies to existing finished documents too.
     * Disabling retention does not restore hidden documents or stop their scheduled erasure.
     * @param period P3M, P6M, P12M, P24M, P60M or null to disable
     * @param accountId workspace override, or null
     * @return saved retention period
     */
    public DocumentRetentionSetting setDocumentRetention(String period, String accountId) {
        if (period != null && !List.of("P3M", "P6M", "P12M", "P24M", "P60M").contains(period)) {
            throw new ValidationException("Retention period must be P3M, P6M, P12M, P24M, P60M or null");
        }
        return httpPut(retentionPath(accountId), new DocumentRetentionSetting(period),
                DocumentRetentionSetting.class);
    }

    /**
     * {@code PUT /accounts/{accountId}/document-retention} for the default workspace.
     * @param period retention period, or null to disable future hiding
     * @return saved retention period
     */
    public DocumentRetentionSetting setDocumentRetention(String period) {
        return setDocumentRetention(period, null);
    }

    /**
     * {@code GET /accounts/{accountId}/document-retention/hidden}. Owners can list restorable documents.
     * @param params optional page and per-page (maximum 100)
     * @param accountId workspace override, or null
     * @return hidden documents, most recently hidden first, with pagination
     */
    public PaginatedResult<HiddenDocument> listHiddenDocuments(Map<String, String> params, String accountId) {
        return httpGetList(retentionPath(accountId) + "/hidden", params, HiddenDocument.class);
    }

    /**
     * {@code GET /accounts/{accountId}/document-retention/hidden} for the default workspace.
     * @param params optional page and per-page
     * @return hidden documents with pagination
     */
    public PaginatedResult<HiddenDocument> listHiddenDocuments(Map<String, String> params) {
        return listHiddenDocuments(params, null);
    }

    /**
     * {@code GET /accounts/{accountId}/document-retention/hidden} for the default workspace.
     * @return first page of hidden documents
     */
    public PaginatedResult<HiddenDocument> listHiddenDocuments() { return listHiddenDocuments(null); }

    /**
     * {@code PUT /accounts/{accountId}/document-retention/hidden/{documentId}/restore}.
     * Restores a retention-hidden document and keeps it permanently. Erasure in progress returns 410.
     * @param documentId document identifier
     * @param accountId workspace override, or null
     * @return resulting document retention status
     */
    public DocumentRetention restoreHiddenDocument(String documentId, String accountId) {
        String path = retentionPath(accountId) + "/hidden/" + requireId(documentId, "Document ID") + "/restore";
        return httpPut(path, null, DocumentRetention.class);
    }

    /**
     * {@code PUT /accounts/{accountId}/document-retention/hidden/{documentId}/restore} in the default workspace.
     * @param documentId document identifier
     * @return resulting document retention status
     */
    public DocumentRetention restoreHiddenDocument(String documentId) {
        return restoreHiddenDocument(documentId, null);
    }
}
