package com.assinafy.sdk.resources;

import com.assinafy.sdk.exceptions.ValidationException;
import com.assinafy.sdk.models.CostEstimate;
import com.assinafy.sdk.models.CreateDocumentFromTemplateOptions;
import com.assinafy.sdk.models.DocumentActivity;
import com.assinafy.sdk.models.DocumentDetails;
import com.assinafy.sdk.models.DocumentListItem;
import com.assinafy.sdk.models.DocumentRetention;
import com.assinafy.sdk.models.DocumentStatus;
import com.assinafy.sdk.models.DocumentVerification;
import com.assinafy.sdk.models.PaginatedResult;
import com.assinafy.sdk.models.SendTokenResult;
import com.assinafy.sdk.models.SigningProgress;
import com.assinafy.sdk.models.Signer;
import com.assinafy.sdk.models.SignerNotificationHistory;
import com.assinafy.sdk.models.Tag;
import com.assinafy.sdk.models.TemplateSigner;
import com.fasterxml.jackson.core.type.TypeReference;
import okhttp3.MediaType;
import okhttp3.MultipartBody;
import okhttp3.OkHttpClient;
import okhttp3.RequestBody;

import java.io.File;
import java.util.LinkedHashMap;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.TimeUnit;

/** Client for document upload, retrieval, artifacts, templates, verification, and document tags. */
public final class DocumentResource extends BaseResource {

    private static final long MAX_UPLOAD_BYTES = 25L * 1024 * 1024;

    /** Upload types by extension: a PDF, or a Word/OpenDocument text file the API converts to PDF. */
    private static final Map<String, MediaType> UPLOAD_TYPES = Map.of(
            "pdf", MediaType.get("application/pdf"),
            "doc", MediaType.get("application/msword"),
            "docx", MediaType.get("application/vnd.openxmlformats-officedocument.wordprocessingml.document"),
            "odt", MediaType.get("application/vnd.oasis.opendocument.text"));

    /** Every status after metadata processing: the document's pages and fields are available. */
    private static final Set<String> READY_STATUSES = Set.of(
            "metadata_ready", "pending_signature", "pending_identity_review", "certificating", "certificated"
    );

    private static final Set<String> FAILED_STATUSES = Set.of(
            "failed", "rejected_by_signer", "rejected_by_user", "expired"
    );

    /**
     * Creates an instance.
     *
     * @param httpClient shared HTTP client
     * @param baseUrl API base URL
     * @param defaultAccountId default account identifier, or {@code null}
     */
    public DocumentResource(OkHttpClient httpClient, String baseUrl, String defaultAccountId) {
        super(httpClient, baseUrl, defaultAccountId);
    }

    /**
     * {@code POST /accounts/{account_id}/documents} — upload a file (multipart {@code file} field) to create a
     * document. The file must be a readable {@code .pdf}, {@code .doc}, {@code .docx} or {@code .odt} no larger
     * than 25&nbsp;MB; the API converts Word and OpenDocument files to PDF.
     *
     * @param file required readable PDF, Word or OpenDocument text file
     * @param accountId account override, or {@code null} for the client default
     * @return created document
     */
    public DocumentDetails upload(File file, String accountId) {
        return upload(file, null, accountId);
    }

    /**
     * {@code POST /accounts/{accountId}/documents} with optional team filing.
     * @param file PDF, DOC, DOCX or ODT file
     * @param teamId team identifier or null to omit it
     * @param accountId workspace override or null
     * @return created document
     */
    public DocumentDetails upload(File file, String teamId, String accountId) {
        return upload(file, teamId, null, accountId);
    }

    /**
     * {@code POST /accounts/{accountId}/documents} with a key that identifies this upload.
     * Repeating the key returns the document it created, whatever the file.
     * @param file PDF, DOC, DOCX or ODT file
     * @param teamId team identifier or null to omit it
     * @param idempotencyKey unique creation key or null
     * @param accountId workspace override or null
     * @return created or existing document
     */
    public DocumentDetails upload(File file, String teamId, String idempotencyKey, String accountId) {
        if (file == null) {
            throw new ValidationException("File is required");
        }
        if (!file.isFile() || !file.canRead()) {
            throw new ValidationException("File does not exist, is not a regular file, or is not readable");
        }
        MediaType type = uploadType(file.getName(), file.length());
        return uploadMultipart(file.getName(), RequestBody.create(file, type), teamId, idempotencyKey, accountId);
    }

    /**
     * {@code POST /accounts/{account_id}/documents}.
     * Returns created document in the default account.
     *
     * @param file required readable PDF, Word or OpenDocument text file
     * @return created document in the default account
     */
    public DocumentDetails upload(File file) {
        return upload(file, null);
    }

    /**
     * {@code POST /accounts/{account_id}/documents}.
     * Uploads an in-memory file.
     *
     * @param bytes required file bytes, at most 25 MB
     * @param fileName required filename ending in {@code .pdf}, {@code .doc}, {@code .docx} or {@code .odt}
     * @param accountId account override, or {@code null} for the client default
     * @return created document
     */
    public DocumentDetails upload(byte[] bytes, String fileName, String accountId) {
        return upload(bytes, fileName, null, accountId);
    }

    /**
     * {@code POST /accounts/{accountId}/documents} with optional team filing.
     * @param bytes file contents
     * @param fileName file name with supported extension
     * @param teamId team identifier or null to omit it
     * @param accountId workspace override or null
     * @return created document
     */
    public DocumentDetails upload(byte[] bytes, String fileName, String teamId, String accountId) {
        return upload(bytes, fileName, teamId, null, accountId);
    }

    /**
     * {@code POST /accounts/{accountId}/documents} with a key that identifies this upload.
     * Repeating the key returns the document it created, whatever the file.
     * @param bytes file contents
     * @param fileName file name with supported extension
     * @param teamId team identifier or null to omit it
     * @param idempotencyKey unique creation key or null
     * @param accountId workspace override or null
     * @return created or existing document
     */
    public DocumentDetails upload(byte[] bytes, String fileName, String teamId, String idempotencyKey,
            String accountId) {
        if (bytes == null || bytes.length == 0) {
            throw new ValidationException("File bytes are required");
        }
        MediaType type = uploadType(fileName, bytes.length);
        return uploadMultipart(fileName, RequestBody.create(bytes, type), teamId, idempotencyKey, accountId);
    }

    /**
     * {@code POST /accounts/{account_id}/documents}.
     * Returns created document in the default account.
     *
     * @param bytes required file bytes, at most 25 MB
     * @param fileName required filename ending in {@code .pdf}, {@code .doc}, {@code .docx} or {@code .odt}
     * @return created document in the default account
     */
    public DocumentDetails upload(byte[] bytes, String fileName) {
        return upload(bytes, fileName, null);
    }

    private static MediaType uploadType(String fileName, long size) {
        if (fileName == null || fileName.isBlank()) {
            throw new ValidationException("File name is required");
        }
        String name = fileName.toLowerCase(Locale.ROOT);
        int dot = name.lastIndexOf('.');
        MediaType type = dot < 0 ? null : UPLOAD_TYPES.get(name.substring(dot + 1));
        if (type == null) {
            throw new ValidationException("Only PDF, DOC, DOCX and ODT files are supported");
        }
        if (size > MAX_UPLOAD_BYTES) {
            throw new ValidationException("File size exceeds maximum allowed (25MB)");
        }
        return type;
    }

    private DocumentDetails uploadMultipart(String fileName, RequestBody fileBody, String teamId,
            String idempotencyKey, String accountId) {
        MultipartBody.Builder multipart = new MultipartBody.Builder()
                .setType(MultipartBody.FORM)
                .addFormDataPart("file", fileName, fileBody);
        if (teamId != null) multipart.addFormDataPart("team_id", requireId(teamId, "Team ID"));
        DocumentDetails document = httpPostIdempotent(accountPath(accountId) + "/documents", multipart.build(),
                DocumentDetails.class, idempotencyKey);
        if (document == null || document.getId() == null) {
            throw new ValidationException("Upload succeeded but no document ID was returned");
        }
        return document;
    }

    /**
     * {@code GET /accounts/{account_id}/documents} — list the workspace's documents. Supported query
     * parameters: {@code status}, {@code method}, {@code search}, {@code tags}, {@code envelope_id},
     * {@code sort}, plus pagination ({@code page}, {@code per-page}). The {@code per_page}/{@code perPage} key is normalized to {@code per-page}.
     *
     * @param params optional filters, sorting, and pagination values
     * @param accountId account override, or {@code null} for the client default
     * @return document page and response-header pagination metadata
     */
    public PaginatedResult<DocumentListItem> list(Map<String, String> params, String accountId) {
        return httpGetList(accountPath(accountId) + "/documents", params, DocumentListItem.class);
    }

    /**
     * {@code GET /accounts/{account_id}/documents}.
     * Returns default account's document page.
     *
     * @param params optional filters, sorting, and pagination values
     * @return default account's document page
     */
    public PaginatedResult<DocumentListItem> list(Map<String, String> params) {
        return list(params, null);
    }

    /**
     * {@code GET /accounts/{account_id}/documents}.
     * Returns default account's first document page.
     *
     * @return default account's first document page
     */
    public PaginatedResult<DocumentListItem> list() {
        return list(null, null);
    }

    /**
     * {@code GET /accounts/{account_id}/documents/search} — lightweight document search. Returns the same
     * paginated {@link DocumentListItem} shape as {@link #list(Map, String)} but without the expanded
     * {@code assignment}/{@code pages} sub-objects, so it is cheaper for autocomplete/typeahead. Accepts
     * {@code search}, {@code status}, {@code method}, {@code tags}, {@code envelope_id},
     * {@code expand=awaiting_certification},
     * {@code sort}, and pagination ({@code page}, {@code per-page}) query parameters.
     *
     * @param params optional search, status, and pagination values
     * @param accountId account override, or {@code null} for the client default
     * @return lightweight document page
     */
    public PaginatedResult<DocumentListItem> search(Map<String, String> params, String accountId) {
        return httpGetList(accountPath(accountId) + "/documents/search", params, DocumentListItem.class);
    }

    /**
     * {@code GET /accounts/{account_id}/documents/search}.
     * Returns default account's lightweight document page.
     *
     * @param params optional search, status, and pagination values
     * @return default account's lightweight document page
     */
    public PaginatedResult<DocumentListItem> search(Map<String, String> params) {
        return search(params, null);
    }

    /**
     * {@code GET /documents/statuses}.
     *
     * @return document status catalogue, never {@code null}
     */
    public List<DocumentStatus> statuses() {
        return orEmpty(httpGet("/documents/statuses", new TypeReference<List<DocumentStatus>>() {}));
    }

    /**
     * {@code GET /documents/{document_id}}.
     *
     * @param documentId required document identifier
     * @return full document details, including pages and assignment
     */
    public DocumentDetails details(String documentId) {
        return details(documentId, null);
    }

    /**
     * {@code GET /documents/{documentId}} with optional workspace expansions.
     * @param documentId document identifier
     * @param params optional expand=envelope_id,envelope
     * @return document details
     */
    public DocumentDetails details(String documentId, Map<String, String> params) {
        return httpGet(documentPath(documentId), params, DocumentDetails.class);
    }

    /**
     * {@code GET /documents/{documentId}} with only the signer's access code.
     * @param documentId document sent to this signer
     * @param signerAccessCode required signer access code
     * @return document with only this signer's assignment items
     */
    public DocumentDetails detailsAsSigner(String documentId, String signerAccessCode) {
        return details(documentId, signerAccessCodeQuery(signerAccessCode));
    }

    private String documentPath(String documentId) {
        return "/documents/" + requireId(documentId, "Document ID");
    }

    /**
     * {@code GET /documents/{document_id}}.
     * Alias for {@link #details(String)}.
     *
     * @param documentId required document identifier
     * @return full document details
     */
    public DocumentDetails get(String documentId) {
        return details(documentId);
    }

    /**
     * {@code GET /documents/{documentId}/watchers}. API key or user session only.
     * @param documentId document identifier
     * @return watcher contacts in stored order, never null
     */
    public List<Signer> listWatchers(String documentId) {
        return orEmpty(httpGet(documentPath(documentId) + "/watchers",
                new TypeReference<List<Signer>>() {}));
    }

    /**
     * {@code PUT /documents/{documentId}/watchers}. Replaces watchers until the document ends.
     * Each contact needs an email address. Watchers receive a final status email without a link or file.
     * API key or user session only; an empty list removes every watcher.
     * @param documentId document identifier
     * @param watcherIds up to ten workspace contact identifiers
     * @return saved watcher contacts, never null
     */
    public List<Signer> setWatchers(String documentId, List<String> watcherIds) {
        String path = documentPath(documentId);
        if (watcherIds == null || watcherIds.size() > 10) {
            throw new ValidationException("Watcher IDs must be a list of at most ten contacts");
        }
        for (String watcherId : watcherIds) requireId(watcherId, "Watcher ID");
        return orEmpty(httpPut(path + "/watchers", Map.of("watcher_ids", watcherIds),
                new TypeReference<List<Signer>>() {}, Map.of()));
    }

    /**
     * {@code GET /documents/{documentId}/notification-history}. Requires documents:read for OAuth.
     * @param documentId document identifier
     * @return each signer's tracked notifications, including delivered_at and opened_at, never null
     */
    public List<SignerNotificationHistory> notificationHistory(String documentId) {
        return orEmpty(httpGet(documentPath(documentId) + "/notification-history",
                new TypeReference<List<SignerNotificationHistory>>() {}));
    }

    /**
     * Polls {@code GET /documents/{document_id}} until the document reaches a ready status
     * ({@code metadata_ready}, {@code pending_signature}, or {@code certificated}), throwing a
     * {@link ValidationException} if it enters a failed status or the {@code maxWaitMs} budget elapses.
     *
     * @param documentId required document identifier
     * @param maxWaitMs positive maximum wait in milliseconds
     * @param pollIntervalMs positive polling interval in milliseconds
     * @return first ready document response
     * @throws ValidationException on invalid timing, failed status, interruption, or timeout
     */
    public DocumentDetails waitUntilReady(String documentId, long maxWaitMs, long pollIntervalMs) {
        String id = requireId(documentId, "Document ID");
        if (maxWaitMs <= 0) {
            throw new ValidationException("Maximum wait must be greater than zero");
        }
        if (pollIntervalMs <= 0) {
            throw new ValidationException("Poll interval must be greater than zero");
        }
        long start = System.nanoTime();
        long maxWaitNanos = TimeUnit.MILLISECONDS.toNanos(maxWaitMs);

        while (System.nanoTime() - start < maxWaitNanos) {
            DocumentDetails d = details(id);
            String status = d != null && d.getStatus() != null ? d.getStatus() : "unknown";
            if (READY_STATUSES.contains(status)) {
                return d;
            }
            if (FAILED_STATUSES.contains(status)) {
                throw new ValidationException("Document processing failed with status: " + status);
            }
            try {
                long remainingNanos = maxWaitNanos - (System.nanoTime() - start);
                if (remainingNanos <= 0) break;
                long sleepNanos = Math.min(TimeUnit.MILLISECONDS.toNanos(pollIntervalMs), remainingNanos);
                TimeUnit.NANOSECONDS.sleep(sleepNanos);
                if (sleepNanos == remainingNanos) break;
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new ValidationException("Interrupted while waiting for document to be ready", e);
            }
        }
        throw new ValidationException("Timeout waiting for document to be ready");
    }

    /**
     * {@code GET /documents/{document_id}}.
     * Waits up to 30 seconds, polling every two seconds.
     *
     * @param documentId required document identifier
     * @return first ready document response
     */
    public DocumentDetails waitUntilReady(String documentId) {
        return waitUntilReady(documentId, 30_000, 2_000);
    }

    /**
     * {@code GET /documents/{document_id}/download/{artifact_name}} — download a document artifact as bytes.
     *
     * <p>Common artifact names are {@code "original"} (always available after upload) and {@code "certificated"}
     * (the final signed PDF, available only once the document is certificated). When {@code artifactName} is
     * {@code null} this defaults to {@code "certificated"}; requesting an artifact that does not yet exist
     * raises an {@link com.assinafy.sdk.exceptions.ApiException} (HTTP 404, "Artefato não está disponível").</p>
     *
     * @param documentId required document identifier
     * @param artifactName artifact name, or {@code null} for {@code certificated}
     * @return artifact bytes
     */
    public byte[] download(String documentId, String artifactName) {
        String path = documentPath(documentId);
        String artifact = requireId(artifactName != null ? artifactName : "certificated", "Artifact name");
        return httpGetBinary(path + "/download/" + artifact);
    }

    /**
     * {@code GET /documents/{documentId}/download/original} with only the signer's access code.
     * @param documentId document sent to this signer
     * @param signerAccessCode required signer access code
     * @return original PDF bytes
     */
    public byte[] downloadOriginalAsSigner(String documentId, String signerAccessCode) {
        return httpGetBinary(documentPath(documentId) + "/download/original",
                signerAccessCodeQuery(signerAccessCode));
    }

    /**
     * {@code GET /documents/{document_id}/download/{artifact_name}}.
     * Convenience for {@link #download(String, String)} with the {@code "certificated"} artifact — the final
     * signed PDF. Use {@code download(id, "original")} to fetch the originally uploaded PDF instead.
     *
     * @param documentId required document identifier
     * @return certificated PDF bytes
     */
    public byte[] download(String documentId) {
        return download(documentId, "certificated");
    }

    /**
     * {@code GET /documents/{document_id}/thumbnail}.
     *
     * @param documentId required document identifier
     * @return thumbnail image bytes
     */
    public byte[] thumbnail(String documentId) {
        return thumbnail(documentId, null);
    }

    /**
     * {@code GET /documents/{documentId}/thumbnail} with the selected render.
     * @param documentId document identifier
     * @param artifact {@code certificated} for the signed render, or {@code null} for the original
     * @return thumbnail bytes
     */
    public byte[] thumbnail(String documentId, String artifact) {
        return httpGetBinary(documentPath(documentId) + "/thumbnail", queryParams("artifact", artifact));
    }

    /**
     * {@code GET /documents/{documentId}/thumbnail} with only the signer's access code.
     * @param documentId document sent to this signer
     * @param signerAccessCode required signer access code
     * @return thumbnail of the original document
     */
    public byte[] thumbnailAsSigner(String documentId, String signerAccessCode) {
        return httpGetBinary(documentPath(documentId) + "/thumbnail", signerAccessCodeQuery(signerAccessCode));
    }

    /**
     * {@code GET /documents/{document_id}/pages/{page_id}/download}.
     *
     * @param documentId required document identifier
     * @param pageId required page identifier
     * @return rendered page image bytes
     */
    public byte[] downloadPage(String documentId, String pageId) {
        return downloadPage(documentId, pageId, null);
    }

    /**
     * {@code GET /documents/{documentId}/pages/{pageId}/download} with the selected render.
     * @param documentId document identifier
     * @param pageId page identifier
     * @param artifact {@code certificated} for the signed render, or {@code null} for the original
     * @return page image bytes
     */
    public byte[] downloadPage(String documentId, String pageId, String artifact) {
        return httpGetBinary(pagePath(documentId, pageId), queryParams("artifact", artifact));
    }

    /**
     * {@code GET /documents/{documentId}/pages/{pageId}/download} with only the signer's access code.
     * @param documentId document sent to this signer
     * @param pageId page identifier
     * @param signerAccessCode required signer access code
     * @return original page image bytes
     */
    public byte[] downloadPageAsSigner(String documentId, String pageId, String signerAccessCode) {
        return httpGetBinary(pagePath(documentId, pageId), signerAccessCodeQuery(signerAccessCode));
    }

    private String pagePath(String documentId, String pageId) {
        return documentPath(documentId) + "/pages/" + requireId(pageId, "Page ID") + "/download";
    }

    /**
     * {@code GET /documents/{document_id}/activities} — the first page (20 entries) of activity, optionally oldest
     * first with {@code sort=id}; the default is newest first ({@code -id}). Use
     * {@link #activitiesPage(String, Map)} to read further pages.
     *
     * @param documentId required document identifier
     * @param sort optional {@code id} or {@code -id}
     * @return first page of activity entries, never {@code null}
     */
    public List<DocumentActivity> activities(String documentId, String sort) {
        return new ArrayList<>(activitiesPage(documentId, queryParams("sort", sort)).getData());
    }

    /**
     * {@code GET /documents/{document_id}/activities}: the first page in the default newest-first order.
     *
     * @param documentId required document identifier
     * @return first page of activity entries, never {@code null}
     */
    public List<DocumentActivity> activities(String documentId) { return activities(documentId, null); }

    /**
     * {@code DELETE /documents/{document_id}}.
     *
     * @param documentId required identifier of a document in a deletable status
     */
    public void delete(String documentId) {
        httpDelete(documentPath(documentId));
    }

    /**
     * {@code DELETE /documents/{document_id}?unassigned_only=...}. When true, the API atomically refuses to
     * delete a document that already has an assignment instead of cancelling it first.
     *
     * @param documentId required identifier of a document in a deletable status
     * @param unassignedOnly whether to delete only when the document has no assignment
     */
    public void delete(String documentId, boolean unassignedOnly) {
        httpDelete(documentPath(documentId), new TypeReference<Object>() {},
                Map.of("unassigned_only", Boolean.toString(unassignedOnly)));
    }

    /**
     * {@code PUT /documents/{documentId}/cancel} — cancel a document in {@code pending_signature} or
     * {@code pending_identity_review} and keep it. The document moves to {@code rejected_by_user}, its signers
     * and owner are notified, and its files and history remain. A document whose signers have all signed answers
     * HTTP 409 {@code DocumentClosed}; a document inside an open envelope answers HTTP 409 {@code EnvelopeOpen}
     * (cancel the envelope or remove the document from it instead).
     *
     * @param documentId required document identifier
     * @return the cancelled document
     */
    public DocumentDetails cancel(String documentId) {
        return httpPut(documentPath(documentId) + "/cancel", null, DocumentDetails.class);
    }

    private static final int MAX_DOCUMENT_NAME_LENGTH = 255;

    /**
     * {@code PATCH /documents/{document_id}} — rename a document. The request body is {@code {"name": name}} and
     * the updated {@link DocumentDetails} is returned. {@code name} is required and limited to 255 characters;
     * the server normalizes unsupported characters/diacritics.
     *
     * @param documentId required document identifier
     * @param name required new name, at most 255 characters
     * @return updated document
     */
    public DocumentDetails rename(String documentId, String name) {
        String path = documentPath(documentId);
        if (name == null || name.isBlank()) {
            throw new ValidationException("Document name is required");
        }
        if (name.length() > MAX_DOCUMENT_NAME_LENGTH) {
            throw new ValidationException("Document name must be at most " + MAX_DOCUMENT_NAME_LENGTH + " characters");
        }
        return httpPatch(path, Map.of("name", name), DocumentDetails.class);
    }

    /**
     * {@code POST /accounts/{account_id}/templates/{template_id}/documents} — generate a document from a
     * template. Each {@link TemplateSigner} binds a template role to a signer; optional {@code name},
     * {@code message}, {@code expires_at}, {@code editor_fields}, {@code tags}, {@code team_id},
     * {@code require_signature_image}, {@code hide_signers}, {@code hide_signer_count} and
     * {@code max_total_credits} come from {@code options}.
     * The API derives the assignment method from the template and refuses certificate signers when their role
     * has placed fields. Certificate signers must also be alone in their signing step.
     *
     * @param templateId required template identifier
     * @param signers required template role-to-signer mappings
     * @param options optional document, invitation, editor-field, and tag values
     * @param accountId account override, or {@code null} for the client default
     * @return created document
     * @throws ValidationException when required role or signer identity is absent
     */
    public DocumentDetails createFromTemplate(String templateId, List<TemplateSigner> signers,
            CreateDocumentFromTemplateOptions options, String accountId) {
        String tmplId = requireId(templateId, "Template ID");
        validateTemplateSigners(signers, true);
        Map<String, Object> body = templateBody(signers, options);
        if (options != null) {
            if (options.getTeamId() != null) body.put("team_id", requireId(options.getTeamId(), "Team ID"));
            if (options.getName() != null) body.put("name", options.getName());
            if (options.getMessage() != null) body.put("message", options.getMessage());
            if (options.getExpiresAt() != null) body.put("expires_at", options.getExpiresAt());
            if (options.getEditorFields() != null) body.put("editor_fields", options.getEditorFields());
            if (options.getTags() != null) body.put("tags", options.getTags());
            if (options.getMaxTotalCredits() != null) {
                validateCreditCeiling(options.getMaxTotalCredits());
                body.put("max_total_credits", options.getMaxTotalCredits());
            }
        }
        return httpPostIdempotent(accountPath(accountId) + "/templates/" + tmplId + "/documents", body,
                DocumentDetails.class, options == null ? null : options.getIdempotencyKey());
    }

    /**
     * {@code POST /accounts/{account_id}/templates/{template_id}/documents}.
     * Generates from a template in the client's default account.
     *
     * @param templateId required template identifier
     * @param signers required template role-to-signer mappings
     * @param options optional document, invitation, editor-field, and tag values
     * @return created document
     */
    public DocumentDetails createFromTemplate(String templateId, List<TemplateSigner> signers,
            CreateDocumentFromTemplateOptions options) {
        return createFromTemplate(templateId, signers, options, null);
    }

    /**
     * {@code POST /accounts/{account_id}/templates/{template_id}/documents}.
     * Generates from a template with no optional values in the client's default account.
     *
     * @param templateId required template identifier
     * @param signers required template role-to-signer mappings
     * @return created document
     */
    public DocumentDetails createFromTemplate(String templateId, List<TemplateSigner> signers) {
        return createFromTemplate(templateId, signers, null, null);
    }

    /**
     * {@code POST /accounts/{account_id}/templates/{template_id}/documents/estimate-cost} — estimate the credit
     * cost of generating a document from a template for the given signers, without creating it. Inspect
     * {@link CostEstimate#getNeedsExtraDocument()}, {@link CostEstimate#getBlockingReason()}
     * ({@code PendingPayment} / {@code InsufficientDocuments} / {@code InsufficientCredits}),
     * {@link CostEstimate#getHasSufficientResources()}, and {@link CostEstimate#getBreakdown()} to decide.
     * The API derives whether the template produces a virtual assignment; certificate signers must be alone in
     * their signing step.
     *
     * @param templateId required template identifier
     * @param signers required role and optional assignment settings
     * @param accountId account override, or {@code null} for the client default
     * @return template-generation credit estimate
     * @throws ValidationException when required role or signer identity is absent
     */
    public CostEstimate estimateCostFromTemplate(String templateId, List<TemplateSigner> signers,
            String accountId) {
        return estimateCostFromTemplate(templateId, signers, null, accountId);
    }

    /**
     * {@code POST /accounts/{accountId}/templates/{templateId}/documents/estimate-cost}.
     * The signature image and hidden signer settings do not affect the price.
     * @param templateId required template identifier
     * @param signers role mappings and signing methods
     * @param options optional creation settings, of which only {@code require_signature_image},
     *                {@code hide_signers} and {@code hide_signer_count} are sent
     * @param accountId workspace override, or null for the client default
     * @return template-generation credit estimate
     */
    public CostEstimate estimateCostFromTemplate(String templateId, List<TemplateSigner> signers,
            CreateDocumentFromTemplateOptions options, String accountId) {
        String tmplId = requireId(templateId, "Template ID");
        validateTemplateSigners(signers, false);
        List<Map<String, Object>> priced = signers.stream().map(signer -> {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("role_id", signer.getRoleId());
            if (signer.getSignAs() != null) item.put("sign_as", signer.getSignAs());
            if (signer.getVerificationMethod() != null) {
                item.put("verification_method", signer.getVerificationMethod());
            }
            if (signer.getNotificationMethods() != null) {
                item.put("notification_methods", signer.getNotificationMethods());
            }
            if (signer.getStep() != null) item.put("step", signer.getStep());
            if (signer.getEmbedded() != null) item.put("embedded", signer.getEmbedded());
            return item;
        }).toList();
        return httpPost(accountPath(accountId) + "/templates/" + tmplId + "/documents/estimate-cost",
                templateBody(priced, options), CostEstimate.class);
    }

    /**
     * {@code POST /accounts/{account_id}/templates/{template_id}/documents/estimate-cost}.
     * Returns default account's template-generation credit estimate.
     *
     * @param templateId required template identifier
     * @param signers required role and optional assignment settings
     * @return default account's template-generation credit estimate
     */
    public CostEstimate estimateCostFromTemplate(String templateId, List<TemplateSigner> signers) {
        return estimateCostFromTemplate(templateId, signers, null);
    }

    /**
     * {@code GET /documents/{signature_hash}/verify} — verify a document by its signature hash. This endpoint
     * is public (no API key required) and always responds 200; check {@link DocumentVerification#getIsValid()}.
     * When the hash does not resolve to a signed document, {@code isValid} is {@code false} and
     * {@link DocumentVerification#getMessage()} explains why.
     *
     * @param hash required document signature hash
     * @return verification result
     */
    public DocumentVerification verify(String hash) {
        String h = requireId(hash, "Signature hash");
        return httpGet("/documents/" + h + "/verify", DocumentVerification.class);
    }

    /**
     * {@code GET /public/documents/{document_id}} — unauthenticated lookup that returns minimal document
     * info ({@code id}, {@code name}, {@code page_count}, {@code created_by}). Useful for signer landing pages.
     *
     * @param documentId required document identifier
     * @return public document metadata
     */
    public DocumentDetails getPublic(String documentId) {
        String id = requireId(documentId, "Document ID");
        return httpGet("/public/documents/" + id, DocumentDetails.class);
    }

    /**
     * {@code PUT /public/documents/{document_id}/send-token} — email a fresh signing access token to a signer.
     * Unauthenticated endpoint used by signer landing pages; the document must be in {@code pending_signature}
     * status.
     *
     * <p>Request body: {@code {"channel": "email", "recipient": "signer@example.com"}}, both required. Response
     * {@code data}: {@code {"document": {"resource", "id", "name", "page_count", "created_by"}, "channel",
     * "recipient"}}.</p>
     *
     * @param documentId required pending-signature document identifier
     * @param recipient required signer email address
     * @return delivery confirmation with the public document summary
     */
    public SendTokenResult sendTokenByEmail(String documentId, String recipient) {
        String id = requireId(documentId, "Document ID");
        requireEmail(recipient, "Recipient");
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("channel", "email");
        body.put("recipient", recipient);
        return httpPut("/public/documents/" + id + "/send-token", body, SendTokenResult.class);
    }

    /**
     * {@code PUT /public/documents/{document_id}/send-token} with an explicit channel. {@code email} is the only
     * channel the endpoint accepts; use {@link #sendTokenByEmail(String, String)} to receive the response data.
     *
     * @param documentId required pending-signature document identifier
     * @param recipient required signer email address
     * @param channel required {@code email}
     */
    public void sendToken(String documentId, String recipient, String channel) {
        if (!"email".equals(channel)) {
            throw new ValidationException("Channel must be 'email'");
        }
        sendTokenByEmail(documentId, recipient);
    }

    /**
     * {@code GET /accounts/{account_id}/documents/{document_id}/tags}.
     *
     * @param documentId required document identifier
     * @param accountId account override, or {@code null} for the client default
     * @return attached tags, never {@code null}
     */
    public List<Tag> listTags(String documentId, String accountId) {
        return listTags(documentId, Map.of(), accountId);
    }

    /**
     * {@code GET /accounts/{account_id}/documents/{document_id}/tags}.
     *
     * @param documentId required document identifier
     * @param params optional comma-separated tag usage fields in {@code expand}
     * @param accountId account override, or {@code null} for the client default
     * @return attached tags, never {@code null}
     */
    public List<Tag> listTags(String documentId, Map<String, String> params, String accountId) {
        String docId = requireId(documentId, "Document ID");
        return orEmpty(httpGet(accountPath(accountId) + "/documents/" + docId + "/tags", params,
                new TypeReference<List<Tag>>() {}));
    }

    /**
     * {@code GET /accounts/{account_id}/documents/{document_id}/tags}.
     * Returns tags attached in the default account.
     *
     * @param documentId required document identifier
     * @return tags attached in the default account
     */
    public List<Tag> listTags(String documentId) {
        return listTags(documentId, null);
    }

    /**
     * {@code PUT /accounts/{account_id}/documents/{document_id}/tags}.
     *
     * @param documentId required document identifier
     * @param tags replacement tag names; an empty list removes all tags
     * @param accountId account override, or {@code null} for the client default
     * @return attached tags after replacement
     */
    public List<Tag> replaceTags(String documentId, List<String> tags, String accountId) {
        return replaceTags(documentId, tags, Map.of(), accountId);
    }

    /**
     * {@code PUT /accounts/{account_id}/documents/{document_id}/tags}.
     *
     * @param documentId required document identifier
     * @param tags replacement tag names; an empty list removes all tags
     * @param params optional comma-separated tag usage fields in {@code expand}
     * @param accountId account override, or {@code null} for the client default
     * @return attached tags after replacement
     */
    public List<Tag> replaceTags(String documentId, List<String> tags,
            Map<String, String> params, String accountId) {
        String docId = requireId(documentId, "Document ID");
        validateTags(tags, true);
        return orEmpty(httpPut(accountPath(accountId) + "/documents/" + docId + "/tags", Map.of("tags", tags),
                new TypeReference<List<Tag>>() {}, params));
    }

    /**
     * {@code PUT /accounts/{account_id}/documents/{document_id}/tags}.
     * Returns attached tags after replacement in the default account.
     *
     * @param documentId required document identifier
     * @param tags replacement tag names; an empty list removes all tags
     * @return attached tags after replacement in the default account
     */
    public List<Tag> replaceTags(String documentId, List<String> tags) {
        return replaceTags(documentId, tags, null);
    }

    /**
     * {@code POST /accounts/{account_id}/documents/{document_id}/tags}.
     *
     * @param documentId required document identifier
     * @param tags one or more tag names to append
     * @param accountId account override, or {@code null} for the client default
     * @return attached tags after append
     */
    public List<Tag> appendTags(String documentId, List<String> tags, String accountId) {
        return appendTags(documentId, tags, Map.of(), accountId);
    }

    /**
     * {@code POST /accounts/{account_id}/documents/{document_id}/tags}.
     *
     * @param documentId required document identifier
     * @param tags one or more tag names to append
     * @param params optional comma-separated tag usage fields in {@code expand}
     * @param accountId account override, or {@code null} for the client default
     * @return attached tags after append
     */
    public List<Tag> appendTags(String documentId, List<String> tags,
            Map<String, String> params, String accountId) {
        String docId = requireId(documentId, "Document ID");
        validateTags(tags, false);
        return orEmpty(httpPost(accountPath(accountId) + "/documents/" + docId + "/tags", Map.of("tags", tags),
                new TypeReference<List<Tag>>() {}, params));
    }

    /**
     * {@code POST /accounts/{account_id}/documents/{document_id}/tags}.
     * Returns attached tags after append in the default account.
     *
     * @param documentId required document identifier
     * @param tags one or more tag names to append
     * @return attached tags after append in the default account
     */
    public List<Tag> appendTags(String documentId, List<String> tags) {
        return appendTags(documentId, tags, null);
    }

    /**
     * {@code DELETE /accounts/{account_id}/documents/{document_id}/tags/{tag_id}} — detach a single tag from a
     * document (the tag itself is not deleted from the workspace). Returns the response's {@code detached}
     * flag; an error is raised if the association or IDs are invalid.
     *
     * @param documentId required document identifier
     * @param tagId required tag identifier
     * @param accountId account override, or {@code null} for the client default
     * @return response {@code detached} flag
     */
    public boolean detachTag(String documentId, String tagId, String accountId) {
        String docId = requireId(documentId, "Document ID");
        String tid = requireId(tagId, "Tag ID");
        Map<String, Boolean> result = httpDelete(
                accountPath(accountId) + "/documents/" + docId + "/tags/" + tid,
                new TypeReference<Map<String, Boolean>>() {});
        return result != null && Boolean.TRUE.equals(result.get("detached"));
    }

    /**
     * {@code DELETE /accounts/{account_id}/documents/{document_id}/tags/{tag_id}}.
     * Returns response {@code detached} flag in the default account.
     *
     * @param documentId required document identifier
     * @param tagId required tag identifier
     * @return response {@code detached} flag in the default account
     */
    public boolean detachTag(String documentId, String tagId) {
        return detachTag(documentId, tagId, null);
    }

    /**
     * {@code GET /documents/{document_id}}.
     * Checks the certificated status or strict signer-count equality.
     *
     * @param documentId required document identifier
     * @return {@code true} when certificated or when total signer count equals completed count and is positive
     */
    public boolean isFullySigned(String documentId) {
        DocumentDetails d = details(documentId);
        if (d == null) return false;
        if ("certificated".equals(d.getStatus())) return true;
        if (d.getAssignment() != null && d.getAssignment().getSummary() != null) {
            int total = d.getAssignment().getSummary().getSignerCount();
            int completed = d.getAssignment().getSummary().getCompletedCount();
            return total > 0 && total == completed;
        }
        if (d.getAssignment() != null && d.getAssignment().getSigners() != null) {
            List<Signer> signers = d.getAssignment().getSigners();
            return !signers.isEmpty() && completedSignerCount(signers) == signers.size();
        }
        return false;
    }

    /**
     * {@code GET /documents/{document_id}}.
     * Calculates completion counts and percentage from document assignment data.
     *
     * @param documentId required document identifier
     * @return immutable signing progress
     */
    public SigningProgress getSigningProgress(String documentId) {
        DocumentDetails d = details(documentId);
        int total = 0;
        int signed = 0;
        if (d != null && d.getAssignment() != null) {
            if (d.getAssignment().getSummary() != null) {
                total = d.getAssignment().getSummary().getSignerCount();
                signed = d.getAssignment().getSummary().getCompletedCount();
            } else if (d.getAssignment().getSigners() != null) {
                total = d.getAssignment().getSigners().size();
                signed = completedSignerCount(d.getAssignment().getSigners());
            }
        }
        int pending = Math.max(total - signed, 0);
        double percentage = total > 0 ? Math.round((double) signed / total * 10_000.0) / 100.0 : 0;
        return new SigningProgress(signed, total, percentage, pending);
    }

    private static int completedSignerCount(List<Signer> signers) {
        return (int) signers.stream().filter(signer -> Boolean.TRUE.equals(signer.getCompleted())).count();
    }

    private static Map<String, Object> templateBody(List<?> signers, CreateDocumentFromTemplateOptions options) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("signers", signers);
        if (options != null) {
            if (options.getRequireSignatureImage() != null) {
                body.put("require_signature_image", options.getRequireSignatureImage());
            }
            if (options.getHideSigners() != null) body.put("hide_signers", options.getHideSigners());
            if (options.getHideSignerCount() != null) body.put("hide_signer_count", options.getHideSignerCount());
        }
        return body;
    }

    private void validateTemplateSigners(List<TemplateSigner> signers, boolean requireSignerIdentity) {
        if (signers == null || signers.isEmpty()) {
            throw new ValidationException("At least one template signer is required");
        }
        for (TemplateSigner signer : signers) {
            if (signer == null || signer.getRoleId() == null || signer.getRoleId().isBlank()) {
                throw new ValidationException("Template signer role ID is required");
            }
            validateSignerMethods(signer.getVerificationMethod(), signer.getNotificationMethods(),
                    signer.getEmbedded());
            if (requireSignerIdentity && (signer.getId() == null || signer.getId().isBlank())) {
                requireEmail(signer.getEmail(), "Template signer email");
            }
        }
        // Only the server knows which template roles are copy receivers and do not occupy signing steps.
    }

    private void validateTags(List<String> tags, boolean allowEmpty) {
        if (tags == null) {
            throw new ValidationException("Tag values are required");
        }
        if (!allowEmpty && tags.isEmpty()) {
            throw new ValidationException("At least one tag value is required");
        }
        for (String tag : tags) {
            if (tag == null || tag.isBlank()) {
                throw new ValidationException("Tag names cannot be blank");
            }
        }
    }

    /**
     * {@code GET /documents/{documentId}/activities} with pagination metadata.
     * @param documentId document identifier
     * @param params optional sort, page and per-page
     * @return activity page
     */
    public PaginatedResult<DocumentActivity> activitiesPage(String documentId, Map<String, String> params) {
        return httpGetList(documentPath(documentId) + "/activities", params,
                DocumentActivity.class);
    }

    private String retentionPath(String documentId) {
        return documentPath(documentId) + "/retention";
    }

    /**
     * {@code GET /documents/{documentId}/retention}. Requires an eligible workspace owner.
     * @param documentId document identifier
     * @return announced hiding date and permanent exemption flag
     */
    public DocumentRetention getRetention(String documentId) {
        return httpGet(retentionPath(documentId), DocumentRetention.class);
    }

    /**
     * {@code PUT /documents/{documentId}/retention/keep}. Permanently exempts a document from retention.
     * @param documentId document identifier
     * @return retention status after cancelling any announced hiding
     */
    public DocumentRetention keep(String documentId) {
        return httpPut(retentionPath(documentId) + "/keep", null, DocumentRetention.class);
    }
}
