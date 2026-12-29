package com.assinafy.sdk.resources;

import com.assinafy.sdk.exceptions.ValidationException;
import com.assinafy.sdk.models.CreateTagPayload;
import com.assinafy.sdk.models.PaginatedResult;
import com.assinafy.sdk.models.Tag;
import com.assinafy.sdk.models.UpdateTagPayload;
import com.fasterxml.jackson.core.type.TypeReference;
import okhttp3.OkHttpClient;

import java.util.LinkedHashMap;
import java.util.Map;

/** Client for workspace tag creation, listing, update, and deletion. */
public final class TagResource extends BaseResource {

    private static final int MAX_TAG_NAME_LENGTH = 64;

    /**
     * Creates an instance.
     *
     * @param httpClient shared HTTP client
     * @param baseUrl API base URL
     * @param defaultAccountId default account identifier, or {@code null}
     */
    public TagResource(OkHttpClient httpClient, String baseUrl, String defaultAccountId) {
        super(httpClient, baseUrl, defaultAccountId);
    }

    /**
     * {@code GET /accounts/{account_id}/tags}.
     *
     * @param params optional {@code search} and comma-separated {@code expand} values
     * @param accountId account override, or {@code null} for the client default
     * @return workspace tag page
     */
    public PaginatedResult<Tag> list(Map<String, String> params, String accountId) {
        return httpGetList(accountPath(accountId) + "/tags", params, Tag.class);
    }

    /**
     * {@code GET /accounts/{account_id}/tags}.
     * Returns default account's tag page.
     *
     * @param params optional {@code search} and comma-separated {@code expand} values
     * @return default account's tag page
     */
    public PaginatedResult<Tag> list(Map<String, String> params) {
        return list(params, null);
    }

    /**
     * {@code GET /accounts/{account_id}/tags}.
     * Returns default account's first tag page.
     *
     * @return default account's first tag page
     */
    public PaginatedResult<Tag> list() {
        return list(null, null);
    }

    /**
     * {@code POST /accounts/{account_id}/tags}.
     *
     * @param payload required tag fields
     * @param accountId account override, or {@code null} for the client default
     * @return created tag
     */
    public Tag create(CreateTagPayload payload, String accountId) {
        return create(payload, Map.of(), accountId);
    }

    /**
     * {@code POST /accounts/{account_id}/tags}.
     *
     * @param payload required tag fields
     * @param params optional comma-separated tag usage fields in {@code expand}
     * @param accountId account override, or {@code null} for the client default
     * @return created tag
     */
    public Tag create(CreateTagPayload payload, Map<String, String> params, String accountId) {
        return create(payload, params, null, accountId);
    }

    /**
     * {@code POST /accounts/{account_id}/tags} with an optional {@code Idempotency-Key}.
     *
     * @param payload required tag fields
     * @param params optional comma-separated tag usage fields in {@code expand}
     * @param idempotencyKey unique creation key; repeating it returns the first result. Null sends no key
     * @param accountId account override, or {@code null} for the client default
     * @return created or existing tag
     */
    public Tag create(CreateTagPayload payload, Map<String, String> params, String idempotencyKey,
            String accountId) {
        validateCreatePayload(payload);
        return httpPostIdempotent(accountPath(accountId) + "/tags", payload, Tag.class, idempotencyKey, params);
    }

    /**
     * {@code POST /accounts/{account_id}/tags}.
     * Returns created tag in the default account.
     *
     * @param payload required tag fields
     * @return created tag in the default account
     */
    public Tag create(CreateTagPayload payload) {
        return create(payload, null);
    }

    /**
     * {@code PUT /accounts/{account_id}/tags/{tag_id}}.
     *
     * @param tagId required tag identifier
     * @param payload required partial tag update
     * @param accountId account override, or {@code null} for the client default
     * @return updated tag
     */
    public Tag update(String tagId, UpdateTagPayload payload, String accountId) {
        return update(tagId, payload, Map.of(), accountId);
    }

    /**
     * {@code PUT /accounts/{account_id}/tags/{tag_id}}.
     *
     * @param tagId required tag identifier
     * @param payload required partial tag update
     * @param params optional comma-separated tag usage fields in {@code expand}
     * @param accountId account override, or {@code null} for the client default
     * @return updated tag
     */
    public Tag update(String tagId, UpdateTagPayload payload, Map<String, String> params, String accountId) {
        String tid = requireId(tagId, "Tag ID");
        Map<String, Object> body = buildUpdateBody(payload);
        return httpPut(accountPath(accountId) + "/tags/" + tid, body, Tag.class, params);
    }

    /**
     * {@code PUT /accounts/{account_id}/tags/{tag_id}}.
     * Returns updated tag in the default account.
     *
     * @param tagId required tag identifier
     * @param payload required partial tag update
     * @return updated tag in the default account
     */
    public Tag update(String tagId, UpdateTagPayload payload) {
        return update(tagId, payload, null);
    }

    /**
     * {@code DELETE /accounts/{account_id}/tags/{tag_id}} - delete a workspace tag. When {@code force} is
     * {@code true} the {@code ?force=true} query is sent, which also detaches the tag from documents and
     * templates. Otherwise deletion fails if the tag is still in use. Returns the response's
     * {@code deleted} flag.
     *
     * @param tagId required tag identifier
     * @param force whether to detach the tag from documents before deletion
     * @param accountId account override, or {@code null} for the client default
     * @return response {@code deleted} flag
     */
    public boolean delete(String tagId, boolean force, String accountId) {
        String tid = requireId(tagId, "Tag ID");
        Map<String, String> query = force ? Map.of("force", "true") : Map.of();
        Map<String, Boolean> result = httpDelete(accountPath(accountId) + "/tags/" + tid,
                new TypeReference<Map<String, Boolean>>() {}, query);
        return result != null && Boolean.TRUE.equals(result.get("deleted"));
    }

    /**
     * {@code DELETE /accounts/{account_id}/tags/{tag_id}}.
     * Returns response {@code deleted} flag in the default account.
     *
     * @param tagId required tag identifier
     * @param force whether to detach the tag from documents before deletion
     * @return response {@code deleted} flag in the default account
     */
    public boolean delete(String tagId, boolean force) {
        return delete(tagId, force, null);
    }

    /**
     * {@code DELETE /accounts/{account_id}/tags/{tag_id}}.
     * Returns response {@code deleted} flag without forced detachment.
     *
     * @param tagId required tag identifier
     * @return response {@code deleted} flag without forced detachment
     */
    public boolean delete(String tagId) {
        return delete(tagId, false, null);
    }

    private void validateCreatePayload(CreateTagPayload payload) {
        if (payload == null) {
            throw new ValidationException("Tag payload is required");
        }
        if (payload.getName() == null || payload.getName().isBlank()) {
            throw new ValidationException("Tag name is required");
        }
        assertNameLength(payload.getName());
    }

    private void assertNameLength(String name) {
        if (name != null && name.strip().replaceAll("\\s+", " ").length() > MAX_TAG_NAME_LENGTH) {
            throw new ValidationException("Tag name must be at most " + MAX_TAG_NAME_LENGTH + " characters");
        }
    }

    private Map<String, Object> buildUpdateBody(UpdateTagPayload payload) {
        if (payload == null) {
            throw new ValidationException("Tag update payload is required");
        }
        Map<String, Object> body = new LinkedHashMap<>();
        if (payload.getName() != null) {
            if (payload.getName().isBlank()) {
                throw new ValidationException("Tag name cannot be blank");
            }
            assertNameLength(payload.getName());
            body.put("name", payload.getName());
        }
        if (payload.isColorSet()) {
            body.put("color", payload.getColor());
        }
        if (body.isEmpty()) {
            throw new ValidationException("At least one tag attribute is required");
        }
        return body;
    }
}
