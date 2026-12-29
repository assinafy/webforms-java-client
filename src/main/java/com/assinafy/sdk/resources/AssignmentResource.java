package com.assinafy.sdk.resources;

import com.assinafy.sdk.exceptions.ValidationException;
import com.assinafy.sdk.models.Approver;
import com.assinafy.sdk.models.Assignment;
import com.assinafy.sdk.models.AssignmentSignEntry;
import com.assinafy.sdk.models.CostEstimate;
import com.assinafy.sdk.models.CreateAssignmentPayload;
import com.assinafy.sdk.models.PaginatedResult;
import com.assinafy.sdk.models.ResendCostEstimate;
import com.assinafy.sdk.models.ResendResult;
import com.assinafy.sdk.models.SignerRef;
import com.assinafy.sdk.models.SignerReplacementPreview;
import com.assinafy.sdk.models.ScheduledSend;
import com.assinafy.sdk.models.SignerCapacity;
import com.assinafy.sdk.models.SignerIdentityReview;
import com.assinafy.sdk.models.WhatsappNotification;
import com.fasterxml.jackson.core.type.TypeReference;
import okhttp3.OkHttpClient;

import java.math.BigDecimal;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Client for account-wide assignment lists and document-scoped assignment operations. */
public final class AssignmentResource extends BaseResource {

    /** Stable validation code used when a certificate signer is not guaranteed a virtual assignment. */
    public static final String DIGITAL_CERTIFICATE_REQUIRES_VIRTUAL_METHOD =
            "digital_certificate_requires_virtual_method";

    /** Stable validation code used when a certificate signer shares a signing step. */
    public static final String DIGITAL_CERTIFICATE_REQUIRES_EXCLUSIVE_STEP =
            "digital_certificate_requires_exclusive_step";

    /**
     * Creates an instance.
     *
     * @param httpClient shared HTTP client
     * @param baseUrl API base URL
     * @param defaultAccountId default account identifier, or {@code null}
     */
    public AssignmentResource(OkHttpClient httpClient, String baseUrl, String defaultAccountId) {
        super(httpClient, baseUrl, defaultAccountId);
    }

    /**
     * {@code GET /assignments} — list assignments across the account.
     *
     * <p>Unlike the other assignment routes this one is not document-scoped; the API takes the account context
     * as the camelCase {@code accountId} query parameter (not a path segment). The SDK supplies it from the
     * client's default account id (or the explicit {@code accountId}). Supports {@code page} / {@code per-page}
     * and returns pagination metadata via {@link PaginatedResult#getMeta()}.</p>
     *
     * @param params optional list filters and pagination query values
     * @param accountId account override, or {@code null} for the client default
     * @return assignment page and response-header pagination metadata
     */
    public PaginatedResult<Assignment> list(Map<String, String> params, String accountId) {
        String id = accountId(accountId);
        Map<String, String> query = new LinkedHashMap<>(params != null ? params : Map.of());
        query.put("accountId", id);
        return httpGetList("/assignments", query, Assignment.class);
    }

    /**
     * {@code GET /assignments}.
     * Returns default account's assignment page.
     *
     * @param params optional list filters and pagination query values
     * @return default account's assignment page
     */
    public PaginatedResult<Assignment> list(Map<String, String> params) {
        return list(params, null);
    }

    /**
     * {@code GET /assignments}.
     * Returns default account's first assignment page.
     *
     * @return default account's first assignment page
     */
    public PaginatedResult<Assignment> list() {
        return list(null, null);
    }

    /**
     * {@code POST /documents/{documentId}/assignments} — request signatures. Request body:
     * {@code {"method": "virtual"|"collect", "signers": [{"id", "verification_method":
     * "Email"|"Whatsapp"|"DigitalCertificate"|"IdDocumentFaceMatchBasic",
     * "notification_methods": ["Email"|"Whatsapp"], "step", "sign_as", "embedded"}],
     * "entries", "message", "expires_at", "copy_receiver_ids", "reminder", "require_scroll_to_end",
     * "require_signature_image", "hide_signers", "hide_signer_count", "max_total_credits", "allow_handoff",
     * "approvers": [{"id", "verification_method"}]}}. Each signer
     * {@code id} is required; {@code method} defaults to virtual and {@code collect} also requires
     * {@code entries}. For collect creation the API can infer signers from the placed fields.
     * Response {@code data}: the {@link Assignment}.
     *
     * @param documentId required document identifier
     * @param payload required virtual or collect assignment body
     * @return created assignment
     * @throws ValidationException when the payload is invalid; certificate signers on {@code collect} use
     *         {@link #DIGITAL_CERTIFICATE_REQUIRES_VIRTUAL_METHOD} in {@link ValidationException#getErrors()}
     */
    public Assignment create(String documentId, CreateAssignmentPayload payload) {
        return create(documentId, payload, null);
    }

    /**
     * {@code POST /documents/{documentId}/assignments} with an optional {@code Idempotency-Key} header.
     * Reuse the same key to recover the current assignment after a lost response. OAuth clients need
     * {@code documents:read} in addition to write access for the key to take effect.
     * @param documentId required document identifier
     * @param payload virtual or collect assignment body
     * @param idempotencyKey case-sensitive key scoped to this document, or null to omit
     * @return created assignment or the existing assignment for this key
     */
    public Assignment create(String documentId, CreateAssignmentPayload payload, String idempotencyKey) {
        String docId = requireId(documentId, "Document ID");
        return httpPostIdempotent("/documents/" + docId + "/assignments", buildPayload(payload, false),
                Assignment.class, idempotencyKey);
    }

    /**
     * {@code POST /documents/{documentId}/scheduled-sends}. Stores an assignment for later delivery.
     * Nothing is sent or charged now. Scheduling requires documents:write for OAuth.
     * @param documentId document identifier
     * @param payload assignment with explicit signers and optional expiration at least two hours after sendAt
     * @param sendAt whole-second ISO 8601 timestamp with offset, one hour to 90 days ahead
     * @return pending scheduled send
     */
    public ScheduledSend schedule(String documentId, CreateAssignmentPayload payload, String sendAt) {
        requireValue(sendAt, "Send time");
        Map<String, Object> body = buildPayload(payload, false);
        if (!body.containsKey("signers")) {
            throw new ValidationException("Scheduled assignments require explicit signers");
        }
        body.put("send_at", sendAt);
        return httpPost("/documents/" + requireId(documentId, "Document ID") + "/scheduled-sends",
                body, ScheduledSend.class);
    }

    /**
     * {@code GET /documents/{documentId}/signer-capacities}. Requires documents:read for OAuth.
     * @param documentId document identifier
     * @return sender-declared capacities in assignment signer order, never null
     */
    public List<SignerCapacity> signerCapacities(String documentId) {
        return orEmpty(httpGet("/documents/" + requireId(documentId, "Document ID") + "/signer-capacities",
                new TypeReference<List<SignerCapacity>>() {}));
    }

    /**
     * {@code POST /documents/{documentId}/assignments/estimate-cost} — estimate the credit cost of an
     * assignment without creating it. Each signer can supply {@code id}, {@code step}, {@code embedded},
     * {@code sign_as}, {@code verification_method} and {@code notification_methods}. Include IDs to price
     * a signer in two capacities once. Include signer IDs with {@code approvers}. Estimates also send
     * {@code allow_handoff}, {@code hide_signers} and {@code hide_signer_count} when specified. A
     * {@code collect} estimate needs {@code entries} only when a signer is listed in two capacities. Inspect
     * {@link CostEstimate#getHasSufficientResources()} and {@link CostEstimate#getBlockingReason()} before creating.
     *
     * @param documentId required document identifier
     * @param payload required virtual or collect estimate body
     * @return credit estimate
     * @throws ValidationException when the payload is invalid; certificate signers on {@code collect} use
     *         {@link #DIGITAL_CERTIFICATE_REQUIRES_VIRTUAL_METHOD} in {@link ValidationException#getErrors()}
     */
    public CostEstimate estimateCost(String documentId, CreateAssignmentPayload payload) {
        String docId = requireId(documentId, "Document ID");
        Map<String, Object> body = buildPayload(payload, true);
        return httpPost("/documents/" + docId + "/assignments/estimate-cost", body, CostEstimate.class);
    }

    /**
     * {@code GET /documents/{documentId}/signers/{signerId}/replacement} previews a sender replacement.
     * @param documentId pending document identifier
     * @param signerId current contact identifier
     * @return ordered documents, required channels and invitation credits
     */
    public SignerReplacementPreview previewReplacement(String documentId, String signerId) {
        return httpGet(replacementPath(documentId, signerId), SignerReplacementPreview.class);
    }

    /**
     * {@code POST /documents/{documentId}/signers/{signerId}/replacement} replaces a pending signer.
     * @param documentId pending document identifier
     * @param signerId current contact identifier
     * @param documentIds all pending IDs in preview order
     * @param replacementSignerId different workspace contact with the required channels
     * @param reason plain text explaining the change, up to 255 characters
     * @param maxTotalCredits non-negative invitation ceiling, or null to omit
     */
    public void replaceSigner(String documentId, String signerId, List<String> documentIds,
                              String replacementSignerId, String reason, BigDecimal maxTotalCredits) {
        String path = replacementPath(documentId, signerId);
        Map<String, Object> body = transferBody(documentIds, reason);
        body.put("signer_id", requireId(replacementSignerId, "Replacement signer ID"));
        if (signerId.equals(replacementSignerId)) {
            throw new ValidationException("Choose a different replacement signer");
        }
        validateCreditCeiling(maxTotalCredits);
        if (maxTotalCredits != null) body.put("max_total_credits", maxTotalCredits);
        httpPostVoid(path, body);
    }

    private String replacementPath(String documentId, String signerId) {
        return "/documents/" + requireId(documentId, "Document ID")
                + "/signers/" + requireId(signerId, "Signer ID") + "/replacement";
    }

    /**
     * {@code POST /documents/{documentId}/assignments/{assignmentId}} — sign the document. For a
     * {@code collect} assignment, {@code entries} is an array of {@code {itemId, fieldId, pageId, value}}
     * objects; a {@code virtual} assignment ignores the body, so pass an empty list (or {@code null}) and the SDK
     * sends {@code []}. Use an exact option for a choice. For checkboxes or numeric values, pass maps
     * with the same keys and a Boolean or Number value.
     *
     * @param documentId required document identifier
     * @param assignmentId required assignment identifier
     * @param signerAccessCode required signer access code
     * @param entries collect-field values, or an empty list / {@code null} for a virtual assignment
     */
    public void sign(String documentId, String assignmentId, String signerAccessCode, List<?> entries) {
        sign(documentId, assignmentId, signerAccessCode, entries, false);
    }

    /**
     * {@code POST /documents/{documentId}/assignments/{assignmentId}} with an optional scroll declaration.
     * @param documentId document identifier
     * @param assignmentId assignment identifier
     * @param signerAccessCode signer credential
     * @param entries collect values, or null or empty for a virtual assignment
     * @param scrolledToEnd true only if the signing page observed the signer reach the document's end
     */
    public void sign(String documentId, String assignmentId, String signerAccessCode, List<?> entries,
            boolean scrolledToEnd) {
        httpPostVoid(assignmentPath(documentId, assignmentId),
                entries != null ? entries : List.of(), signingQuery(signerAccessCode, scrolledToEnd));
    }

    /**
     * {@code POST /documents/{documentId}/assignments/{assignmentId}}.
     * Strongly typed variant of {@link #sign(String, String, String, List)}.
     *
     * @param documentId required document identifier
     * @param assignmentId required assignment identifier
     * @param signerAccessCode required signer access code
     * @param entries collect-field values, or an empty list for a virtual assignment
     */
    public void signEntries(String documentId, String assignmentId, String signerAccessCode,
            List<AssignmentSignEntry> entries) {
        sign(documentId, assignmentId, signerAccessCode, entries, false);
    }

    /**
     * {@code POST /documents/{documentId}/assignments/{assignmentId}} with typed entries and a scroll declaration.
     * @param documentId document identifier
     * @param assignmentId assignment identifier
     * @param signerAccessCode signer credential
     * @param entries collect values, or empty for a virtual assignment
     * @param scrolledToEnd true only if the signer reached the end
     */
    public void signEntries(String documentId, String assignmentId, String signerAccessCode,
            List<AssignmentSignEntry> entries, boolean scrolledToEnd) {
        sign(documentId, assignmentId, signerAccessCode, entries, scrolledToEnd);
    }

    /**
     * {@code PUT /documents/{documentId}/assignments/{assignmentId}/reject} — signer declines the assignment.
     * Request body: {@code {"decline_reason": "..."}} (required, at most 2000 characters).
     *
     * @param documentId required document identifier
     * @param assignmentId required assignment identifier
     * @param signerAccessCode required signer access code
     * @param declineReason required decline reason, at most 2000 characters
     */
    public void decline(String documentId, String assignmentId, String signerAccessCode,
            String declineReason) {
        String path = assignmentPath(documentId, assignmentId) + "/reject";
        requireDeclineReason(declineReason);
        httpPutVoid(path,
                Map.of("decline_reason", declineReason),
                signerAccessCodeQuery(signerAccessCode));
    }

    /**
     * {@code PUT /documents/{documentId}/assignments/{assignmentId}/reset-expiration} — set a new expiration
     * for the assignment.
     *
     * <p>Per the API, a {@code null} {@code expiresAt} is accepted and clears the expiration (the assignment no
     * longer expires); a blank/empty string is rejected before the request. Prefer
     * {@link #clearExpiration(String, String)} when the intent is to remove the expiration.</p>
     *
     * @param documentId required document identifier
     * @param assignmentId required assignment identifier
     * @param expiresAt new ISO-8601 expiration timestamp, or {@code null} to remove the expiration entirely
     * @return updated assignment
     */
    public Assignment resetExpiration(String documentId, String assignmentId, String expiresAt) {
        String path = assignmentPath(documentId, assignmentId) + "/reset-expiration";
        if (expiresAt != null && expiresAt.isBlank()) {
            throw new ValidationException("expires_at must be a valid ISO-8601 timestamp or null");
        }
        Map<String, Object> body = new HashMap<>();
        body.put("expires_at", expiresAt);
        return httpPut(path, body, Assignment.class);
    }

    /**
     * Convenience for {@code PUT /documents/{documentId}/assignments/{assignmentId}/reset-expiration} with a
     * {@code null} {@code expires_at}, which removes the assignment's expiration so it no longer expires.
     *
     * @param documentId required document identifier
     * @param assignmentId required assignment identifier
     * @return updated assignment
     */
    public Assignment clearExpiration(String documentId, String assignmentId) {
        return resetExpiration(documentId, assignmentId, null);
    }

    /**
     * {@code PUT /documents/{documentId}/assignments/{assignmentId}/signers/{signerId}/resend} — resend the
     * signature-request notification to a signer. Response payload: {@code {is_sent, document_id, signer_id}}.
     *
     * @param documentId required document identifier
     * @param assignmentId required assignment identifier
     * @param signerId required signer identifier
     * @return resend result
     */
    public ResendResult resendNotification(String documentId, String assignmentId, String signerId) {
        return httpPut(signerPath(documentId, assignmentId, signerId) + "/resend", null, ResendResult.class);
    }

    /**
     * {@code POST /documents/{documentId}/assignments/{assignmentId}/signers/{signerId}/estimate-resend-cost} —
     * estimate the credit cost of resending a request to a signer. {@link ResendCostEstimate} exposes the
     * complete cost fields and the compact {@code total}/{@code has_sufficient_credits} aliases.
     *
     * @param documentId required document identifier
     * @param assignmentId required assignment identifier
     * @param signerId required signer identifier
     * @return resend credit estimate
     */
    public ResendCostEstimate estimateResendCost(String documentId, String assignmentId, String signerId) {
        return httpPost(signerPath(documentId, assignmentId, signerId) + "/estimate-resend-cost", null,
                ResendCostEstimate.class);
    }

    /**
     * {@code GET /documents/{documentId}/assignments/{assignmentId}/whatsapp-notifications}.
     *
     * @param documentId required document identifier
     * @param assignmentId required assignment identifier
     * @return recorded WhatsApp notifications, never {@code null}
     */
    public List<WhatsappNotification> whatsappNotifications(String documentId, String assignmentId) {
        return orEmpty(httpGet(assignmentPath(documentId, assignmentId) + "/whatsapp-notifications",
                new TypeReference<List<WhatsappNotification>>() {}));
    }

    /**
     * {@code GET /documents/{documentId}/assignments/{assignmentId}/signers/{signerId}/identity-verification}.
     * Returns the account's biometric review and evidence summary. Images are available only while InReview.
     *
     * @param documentId required document identifier
     * @param assignmentId required assignment identifier
     * @param signerId required signer identifier
     * @return verification, evidence summary, and account review state
     */
    public SignerIdentityReview getIdentityVerification(String documentId, String assignmentId, String signerId) {
        return httpGet(identityVerificationPath(documentId, assignmentId, signerId), SignerIdentityReview.class);
    }

    /**
     * {@code GET /documents/{documentId}/assignments/{assignmentId}/signers/{signerId}/identity-verification/images/{name}}.
     * Fetches JPEG, PNG, or PDF evidence while InReview; a decided review returns 404. Keep these bytes private.
     *
     * @param documentId required document identifier
     * @param assignmentId required assignment identifier
     * @param signerId required signer identifier
     * @param name document_front, document_back, document_pdf, or face, as listed in the review
     * @return raw evidence bytes
     * @throws ValidationException when an identifier or image name is invalid
     */
    public byte[] downloadIdentityVerificationImage(String documentId, String assignmentId, String signerId,
            String name) {
        if (name == null || !List.of("document_front", "document_back", "document_pdf", "face").contains(name)) {
            throw new ValidationException("Image name must be document_front, document_back, document_pdf, or face");
        }
        return httpGetBinary(identityVerificationPath(documentId, assignmentId, signerId) + "/images/" + name);
    }

    /**
     * {@code POST /documents/{documentId}/assignments/{assignmentId}/signers/{signerId}/identity-verification/review}.
     * Sends {@code {decision,note?}}. Approval releases certification once all signers finish and all reviews
     * are approved. Rejection cancels the document and notifies signers and copy receivers; the note stays private.
     *
     * @param documentId required document identifier
     * @param assignmentId required assignment identifier
     * @param signerId required signer identifier
     * @param decision Approved or Rejected; the verification must be InReview
     * @param note optional private note of at most 2000 characters, recorded and sent to the provider
     * @return decided verification and review
     * @throws ValidationException when an identifier, decision, or note is invalid
     */
    public SignerIdentityReview reviewIdentityVerification(String documentId, String assignmentId, String signerId,
            String decision, String note) {
        if (!"Approved".equals(decision) && !"Rejected".equals(decision)) {
            throw new ValidationException("Identity review decision must be Approved or Rejected");
        }
        if (note != null && note.length() > 2000) {
            throw new ValidationException("Identity review note must be at most 2000 characters");
        }
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("decision", decision);
        if (note != null) body.put("note", note);
        return httpPost(identityVerificationPath(documentId, assignmentId, signerId) + "/review", body,
                SignerIdentityReview.class);
    }

    private String identityVerificationPath(String documentId, String assignmentId, String signerId) {
        return signerPath(documentId, assignmentId, signerId) + "/identity-verification";
    }

    private Map<String, Object> buildPayload(CreateAssignmentPayload payload, boolean estimate) {
        if (payload == null) {
            throw new ValidationException("Assignment payload is required");
        }
        String method = assignmentMethod(payload.getMethod(), payload.getEntries(), !estimate);
        List<SignerRef> signerRefs = payload.resolveSignerRefs();
        if (signerRefs.isEmpty() && (estimate || "virtual".equals(method))) {
            throw new ValidationException("At least one signer is required");
        }

        for (SignerRef ref : signerRefs) {
            if (ref == null) throw new ValidationException("Signer references cannot be null");
            if (!estimate && (ref.getId() == null || ref.getId().isBlank())) {
                throw new ValidationException("Invalid signer reference: ID is required for this operation");
            }
            validateSignerMethods(ref.getVerificationMethod(), ref.getNotificationMethods(), ref.getEmbedded());
            if (!"virtual".equals(method) && "DigitalCertificate".equals(ref.getVerificationMethod())) {
                throw digitalCertificateRequiresVirtualMethod(method);
            }
        }
        if (!estimate) validateDigitalCertificateSteps(signerRefs);

        Map<String, Object> body = new LinkedHashMap<>();
        body.put("method", method);
        if (!signerRefs.isEmpty()) body.put("signers", signerRefs);
        if (payload.getAllowHandoff() != null) body.put("allow_handoff", payload.getAllowHandoff());
        if (payload.getHideSigners() != null) body.put("hide_signers", payload.getHideSigners());
        if (payload.getHideSignerCount() != null) body.put("hide_signer_count", payload.getHideSignerCount());
        if (payload.getApprovers() != null && !payload.getApprovers().isEmpty()) {
            validateApprovers(payload.getApprovers(), signerRefs);
            body.put("approvers", payload.getApprovers());
        }
        if (!estimate) {
            if (payload.getMaxTotalCredits() != null) {
                validateCreditCeiling(payload.getMaxTotalCredits());
                body.put("max_total_credits", payload.getMaxTotalCredits());
            }
            if (payload.getMessage() != null) body.put("message", payload.getMessage());
            if (payload.getExpiresAt() != null) body.put("expires_at", payload.getExpiresAt());
            if (payload.getCopyReceivers() != null && !payload.getCopyReceivers().isEmpty()) {
                body.put("copy_receiver_ids", payload.getCopyReceivers());
            }
            if (payload.getReminder() != null) body.put("reminder", payload.getReminder());
            if (payload.getRequireScrollToEnd() != null) {
                body.put("require_scroll_to_end", payload.getRequireScrollToEnd());
            }
            if (payload.getRequireSignatureImage() != null) {
                body.put("require_signature_image", payload.getRequireSignatureImage());
            }
        }
        if (payload.getEntries() != null && !payload.getEntries().isEmpty()) {
            body.put("entries", payload.getEntries());
        }
        return body;
    }

    private void validateApprovers(List<Approver> approvers, List<SignerRef> signers) {
        Set<String> ids = new HashSet<>();
        for (SignerRef signer : signers) {
            if (signer.getId() != null) ids.add(requireId(signer.getId(), "Signer ID"));
        }
        if (ids.isEmpty()) throw new ValidationException("Approvals require an explicit signer");
        for (Approver approver : approvers) {
            if (approver == null || !ids.add(requireId(approver.id(), "Approver ID"))) {
                throw new ValidationException("Approvers must be distinct from signers and each other");
            }
            String method = approver.verificationMethod();
            if (method != null && !"Email".equals(method) && !"Whatsapp".equals(method)) {
                throw new ValidationException("Approver verification must use Email or Whatsapp");
            }
        }
    }

    static ValidationException digitalCertificateRequiresVirtualMethod(String method) {
        Map<String, Object> errors = new LinkedHashMap<>();
        errors.put("code", DIGITAL_CERTIFICATE_REQUIRES_VIRTUAL_METHOD);
        errors.put("method", method);
        return new ValidationException("DigitalCertificate signers require method: virtual", errors);
    }

    private static void validateDigitalCertificateSteps(List<SignerRef> signers) {
        Map<Integer, Set<String>> stepSigners = new HashMap<>();
        for (SignerRef signer : signers) {
            int signerStep = signer.getStep() != null ? signer.getStep() : 1;
            stepSigners.computeIfAbsent(signerStep, key -> new HashSet<>()).add(signer.getId());
        }
        for (SignerRef signer : signers) {
            int signerStep = signer.getStep() != null ? signer.getStep() : 1;
            if ("DigitalCertificate".equals(signer.getVerificationMethod())
                    && stepSigners.get(signerStep).size() > 1) {
                Map<String, Object> errors = new LinkedHashMap<>();
                errors.put("code", DIGITAL_CERTIFICATE_REQUIRES_EXCLUSIVE_STEP);
                errors.put("step", signerStep);
                throw new ValidationException("DigitalCertificate signers must be alone in their signing step",
                        errors);
            }
        }
    }
}
