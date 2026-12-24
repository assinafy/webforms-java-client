package com.assinafy.sdk.resources;

import com.fasterxml.jackson.databind.JsonNode;
import com.assinafy.sdk.models.AccountTheme;
import com.assinafy.sdk.models.CertifiedCopy;
import com.assinafy.sdk.exceptions.ValidationException;
import com.assinafy.sdk.models.AcceptTermsResponse;
import com.assinafy.sdk.models.ConfirmSignerDataPayload;
import com.assinafy.sdk.models.CreateSignerPayload;
import com.assinafy.sdk.models.DocumentDetails;
import com.assinafy.sdk.models.IdentityVerificationSession;
import com.assinafy.sdk.models.IdentityVerificationStatus;
import com.assinafy.sdk.models.PaginatedResult;
import com.assinafy.sdk.models.Signer;
import com.assinafy.sdk.models.SignerWorkflow;
import com.assinafy.sdk.models.VerifyEmailResponse;
import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.RequestBody;

import java.util.Arrays;
import java.util.List;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Endpoints accessed by a signer using a short-lived {@code signer-access-code}.
 *
 * <p>Every method taking a signer access code rejects a {@code null} or blank code and sends the code alone
 * as the {@code signer-access-code} query parameter; the client's API key or bearer token never travels with
 * it. The routes that also accept workspace credentials are reached only through the explicit
 * {@code ...AsWorkspace} methods.</p>
 */
public final class SignerSelfResource extends BaseResource {

    private static final MediaType PNG = MediaType.get("image/png");
    private static final MediaType JPEG = MediaType.get("image/jpeg");
    /**
     * Creates an instance.
     *
     * @param httpClient shared HTTP client
     * @param baseUrl API base URL
     */
    public SignerSelfResource(OkHttpClient httpClient, String baseUrl) {
        super(httpClient, baseUrl, null);
    }

    /**
     * {@code GET /signers/self}.
     *
     * @param signerAccessCode required signer access code
     * @return calling signer's profile
     */
    public Signer getSelf(String signerAccessCode) {
        return httpGet("/signers/self", signerAccessCodeQuery(signerAccessCode), Signer.class);
    }

    /**
     * {@code GET /signers/workflow} reads a verified participant's role and pending handoff scope.
     * @param signerAccessCode participant credential
     * @return role and optional handoff preview
     */
    public SignerWorkflow getWorkflow(String signerAccessCode) {
        return httpGet("/signers/workflow", signerAccessCodeQuery(signerAccessCode), SignerWorkflow.class);
    }

    /**
     * {@code POST /signers/approve} records an approver's decision without signing.
     * @param signerAccessCode verified approver credential
     * @param scrolledToEnd true only after the approver reaches the end of the document
     */
    public void approve(String signerAccessCode, boolean scrolledToEnd) {
        httpPostVoid("/signers/approve", Map.of("scrolled_to_end", scrolledToEnd),
                signerAccessCodeQuery(signerAccessCode));
    }

    /**
     * {@code POST /signers/handoff} transfers the pending scope once and expires the original links.
     * @param signerAccessCode verified signer credential
     * @param documentIds all pending IDs in the order returned by the workflow
     * @param recipient new contact with full name and required email or WhatsApp number. Government ID is omitted.
     * @param reason plain text explaining the transfer, up to 255 characters
     */
    public void handoff(String signerAccessCode, List<String> documentIds, CreateSignerPayload recipient,
                        String reason) {
        Map<String, Object> body = transferBody(documentIds, reason);
        body.putAll(signerContact(recipient));
        if (!body.containsKey("email") && !body.containsKey("whatsapp_phone_number")) {
            throw new ValidationException("Handoff requires an email or WhatsApp number");
        }
        httpPostVoid("/signers/handoff", body, signerAccessCodeQuery(signerAccessCode));
    }

    /**
     * {@code GET /signers/identity-verification} — read the biometric verification state. A provider decision
     * may be backfilled by this call. InReview permits signing while the account reviews certification.
     *
     * @param signerAccessCode required signer access code, sent without workspace credentials
     * @return current state, including whether a session can be started
     */
    public IdentityVerificationStatus getIdentityVerification(String signerAccessCode) {
        return httpGet("/signers/identity-verification", signerAccessCodeQuery(signerAccessCode),
                IdentityVerificationStatus.class);
    }

    /**
     * {@code POST /signers/identity-verification} — send {@code {"consent":true}} and open hosted biometric
     * capture. Start only after explicit signer consent and when canStart is true. Pending, InReview,
     * Approved, Declined, and Abandoned sessions cannot restart; an Expired session can be replaced.
     *
     * @param signerAccessCode required signer access code, sent without workspace credentials
     * @param consent explicit consent to biometric processing; must be true
     * @return session identifier, capture bearer URL, and optional expiration
     * @throws ValidationException when consent is false or the access code is missing
     */
    public IdentityVerificationSession startIdentityVerification(String signerAccessCode, boolean consent) {
        if (!consent) {
            throw new ValidationException("Explicit consent to biometric processing is required");
        }
        return httpPost("/signers/identity-verification", Map.of("consent", true),
                IdentityVerificationSession.class, signerAccessCodeQuery(signerAccessCode));
    }

    /**
     * {@code GET /sign} — retrieve the signer-facing document and assignment details. While the document is
     * still being prepared the API responds 409 (surfaced as an {@link com.assinafy.sdk.exceptions.ApiException}
     * with {@code getStatusCode() == 409}); retry with backoff until it succeeds.
     *
     * @param signerAccessCode required signer access code
     * @param hasAcceptedTerms optional terms-acceptance state sent as a query parameter
     * @return signer-facing document and assignment details
     */
    public DocumentDetails getSign(String signerAccessCode, Boolean hasAcceptedTerms) {
        return getSign(signerAccessCode, hasAcceptedTerms, null, null);
    }

    /**
     * {@code GET /sign}.
     * Returns signer-facing document and assignment details.
     *
     * @param signerAccessCode required signer access code
     * @return signer-facing document and assignment details
     */
    public DocumentDetails getSign(String signerAccessCode) {
        return getSign(signerAccessCode, null);
    }

    /**
     * {@code PUT /signers/accept-terms} — accept the platform terms of use. The {@code signer-access-code} is
     * sent as the required query parameter (the endpoint takes no request body).
     *
     * @param signerAccessCode required signer access code
     * @return terms-acceptance result, or {@code null} when the response envelope has no data
     */
    public AcceptTermsResponse acceptTerms(String signerAccessCode) {
        return httpPut("/signers/accept-terms", null, AcceptTermsResponse.class,
                signerAccessCodeQuery(signerAccessCode));
    }

    /**
     * {@code PUT /signers/language} selects the signing page and message language before verification.
     * @param signerAccessCode required signer access code
     * @param language pt-BR, en, or a supported regional variant
     * @return canonical language saved for the signer
     */
    public String setLanguage(String signerAccessCode, String language) {
        requireValue(language, "Language");
        JsonNode result = httpPut("/signers/language", Map.of("language", language), JsonNode.class,
                signerAccessCodeQuery(signerAccessCode));
        if (result == null || !result.path("language").isTextual()) {
            throw new ValidationException("Missing signer language in response");
        }
        return result.get("language").asText();
    }

    /**
     * {@code PUT /signers/stop-reminders} — stop automatic reminders for this signing request. The endpoint
     * takes no request body and leaves manual reminders and deadline notices enabled.
     *
     * @param signerAccessCode required signer access code
     */
    public void stopReminders(String signerAccessCode) {
        httpPutVoid("/signers/stop-reminders", null, signerAccessCodeQuery(signerAccessCode));
    }

    /**
     * {@code POST /verify} — verify the signer's one-time Email or Whatsapp code. The {@code signer-access-code}
     * is sent as the required query parameter and the body carries only
     * {@code {"verification-code": ...}}.
     *
     * @param verificationCode required one-time verification code
     * @param signerAccessCode required signer access code
     * @return verification confirmation and optional access token, or {@code null} when the response envelope
     *         has no data
     */
    public VerifyEmailResponse verifyEmail(String verificationCode, String signerAccessCode) {
        if (verificationCode == null || verificationCode.isBlank()) {
            throw new ValidationException("Verification code is required");
        }
        Map<String, Object> body = Map.of("verification-code", verificationCode);
        return optionalObjectResult(httpPost("/verify", body, JsonNode.class,
                signerAccessCodeQuery(signerAccessCode)), VerifyEmailResponse.class);
    }

    /**
     * {@code PUT /documents/{documentId}/signers/confirm-data} — confirm/update the signer's identifying data
     * before signing. Current fields are {@code email}, {@code whatsapp_phone_number} and
     * {@code has_accepted_terms}; the signer access code is required. Empty success arrays return null.
     *
     * @param documentId required document identifier
     * @param signerAccessCode required signer access code
     * @param payload required identifying data to confirm
     * @return optional signer object, or null for an empty success response
     */
    public Signer confirmSignerData(String documentId, String signerAccessCode, ConfirmSignerDataPayload payload) {
        String docId = requireId(documentId, "Document ID");
        if (payload == null) {
            throw new ValidationException("Payload is required");
        }
        return optionalObjectResult(httpPut("/documents/" + docId + "/signers/confirm-data", payload, JsonNode.class,
                signerAccessCodeQuery(signerAccessCode)), Signer.class);
    }

    /**
     * {@code POST /signature} — upload the signer's signature or initial image.
     *
     * <p>The raw PNG or JPEG replaces the stored image for future signatures. Virtual assignments with
     * {@code require_signature_image} need a signature, and collect assignments also need initials.
     * The API responds with a JSON envelope ({@code {"status":200,"message":"","data":[]}}), so this
     * method returns {@code void} and raises an
     * {@link com.assinafy.sdk.exceptions.ApiException} on an error envelope or non-2xx status.</p>
     *
     * @param signerAccessCode access code for the signer
     * @param imageBytes raw PNG or JPEG bytes
     * @param type either {@code "signature"} or {@code "initial"}; defaults to {@code "signature"}
     * @param reuse when non-{@code null}, sets the {@code reuse} query parameter, which controls whether the
     *              signer's saved signature may be reused across documents ({@code is_signature_reusable})
     */
    public void uploadSignature(String signerAccessCode, byte[] imageBytes, String type, Boolean reuse) {
        if (imageBytes == null || imageBytes.length == 0) {
            throw new ValidationException("Signature image bytes are required");
        }
        String signatureType = resolveSignatureType(type);
        MediaType mediaType = detectImageMediaType(imageBytes);
        RequestBody body = RequestBody.create(imageBytes, mediaType);
        Map<String, String> params = signatureQuery(signerAccessCode, signatureType, reuse);
        httpPost("/signature", body, Object.class, params);
    }

    /**
     * {@code POST /signature} without a reuse choice.
     *
     * @param signerAccessCode required signer access code
     * @param imageBytes required PNG or JPEG bytes
     * @param type {@code signature}, {@code initial}, or {@code null} for {@code signature}
     */
    public void uploadSignature(String signerAccessCode, byte[] imageBytes, String type) {
        uploadSignature(signerAccessCode, imageBytes, type, null);
    }

    /**
     * {@code GET /signature/{type}}.
     *
     * @param signerAccessCode required signer access code
     * @param type {@code signature}, {@code initial}, or {@code null} for {@code signature}
     * @return signature or initial image bytes
     */
    public byte[] downloadSignature(String signerAccessCode, String type) {
        return httpGetBinary("/signature/" + resolveSignatureType(type), signerAccessCodeQuery(signerAccessCode));
    }

    /**
     * {@code GET /signers/{signer_id}/document} — fetch the document currently associated with the signer
     * access code, without exposing other signers' pages or fields.
     *
     * @param signerId required signer identifier
     * @param signerAccessCode required signer access code
     * @return current document
     */
    public DocumentDetails getCurrentDocument(String signerId, String signerAccessCode) {
        return getCurrentDocument(signerId, signerAccessCode, null);
    }

    /**
     * {@code GET /signers/{signerId}/document} with optional envelope expansion.
     * @param signerId signer identifier
     * @param signerAccessCode required signer credential
     * @param expand optional envelope expansion
     * @return signer document view
     */
    public DocumentDetails getCurrentDocument(String signerId, String signerAccessCode, String expand) {
        String sid = requireId(signerId, "Signer ID");
        Map<String, String> query = new LinkedHashMap<>(signerAccessCodeQuery(signerAccessCode));
        if (expand != null) query.put("expand", expand);
        return httpGet("/signers/" + sid + "/document", query, DocumentDetails.class);
    }

    /**
     * {@code GET /signers/{signer_id}/documents} as the signer.
     *
     * @param signerId required signer identifier
     * @param signerAccessCode required signer access code
     * @return first page of the signer's documents
     */
    public PaginatedResult<DocumentDetails> listDocuments(String signerId, String signerAccessCode) {
        return listDocuments(signerId, signerAccessCode, null);
    }

    /**
     * {@code GET /signers/{signer_id}/documents} as the signer, with pagination ({@code page}, {@code per-page})
     * and optional search, status, method, sort and {@code envelope_id}. Only the access code authenticates
     * the request. Response {@code data}: an array of documents, with pagination in the
     * {@code X-Pagination-*} headers. Check {@link DocumentDetails#getReadable()} for each document.
     * To search by term, use
     * {@link #searchDocuments(String, String, String)}.
     *
     * @param signerId required signer identifier
     * @param signerAccessCode required signer access code
     * @param params optional filters, sorting and pagination
     * @return page of the signer's documents
     * @throws ValidationException when the access code is absent or blank
     */
    public PaginatedResult<DocumentDetails> listDocuments(String signerId, String signerAccessCode,
            Map<String, String> params) {
        return signerDocuments(signerId, "/documents", params, signerAccessCodeQuery(signerAccessCode));
    }

    /**
     * {@code GET /signers/{signer_id}/documents} with the workspace's own credentials (API key or bearer token).
     * The signer must belong to the workspace. Accepts pagination ({@code page}, {@code per-page}) and optional
     * search, status, method, sort, tags and {@code envelope_id}.
     *
     * @param signerId required signer identifier
     * @param params optional filters, sorting and pagination
     * @return page of the signer's documents
     */
    public PaginatedResult<DocumentDetails> listDocumentsAsWorkspace(String signerId, Map<String, String> params) {
        return signerDocuments(signerId, "/documents", params, Map.of());
    }

    /**
     * {@code GET /signers/{signer_id}/documents/search} as the signer — search the signer's documents by term.
     * Only the access code authenticates the request; {@code searchTerm} is sent as {@code search} when
     * non-blank. Response {@code data}: an array of compact documents.
     *
     * @param signerId required signer identifier
     * @param signerAccessCode required signer access code
     * @param searchTerm optional search term
     * @return matching document page
     * @throws ValidationException when the access code is absent or blank
     */
    public PaginatedResult<DocumentDetails> searchDocuments(String signerId, String signerAccessCode,
            String searchTerm) {
        return searchDocuments(signerId, signerAccessCode, searchTerm, null);
    }

    /**
     * {@code GET /signers/{signer_id}/documents/search} as the signer, optionally limited to one envelope.
     *
     * @param signerId required signer identifier
     * @param signerAccessCode required signer access code
     * @param searchTerm optional search term
     * @param envelopeId optional envelope identifier
     * @return matching document page
     */
    public PaginatedResult<DocumentDetails> searchDocuments(String signerId, String signerAccessCode,
            String searchTerm, String envelopeId) {
        return searchDocumentsPage(signerId, signerAccessCode, searchParams(searchTerm, envelopeId));
    }

    /**
     * {@code GET /signers/{signer_id}/documents/search} with the workspace's own credentials (API key or bearer
     * token). The signer must belong to the workspace; {@code searchTerm} is sent as {@code search} when
     * non-blank.
     *
     * @param signerId required signer identifier
     * @param searchTerm optional search term
     * @return matching document page
     */
    public PaginatedResult<DocumentDetails> searchDocumentsAsWorkspace(String signerId, String searchTerm) {
        return searchDocumentsAsWorkspace(signerId, searchTerm, null);
    }

    /**
     * {@code GET /signers/{signer_id}/documents/search} with workspace credentials, optionally limited to one
     * envelope.
     *
     * @param signerId required signer identifier
     * @param searchTerm optional search term
     * @param envelopeId optional envelope identifier
     * @return matching document page
     */
    public PaginatedResult<DocumentDetails> searchDocumentsAsWorkspace(String signerId,
            String searchTerm, String envelopeId) {
        return searchDocumentsPageAsWorkspace(signerId, searchParams(searchTerm, envelopeId));
    }

    /**
     * {@code GET /signers/{signerId}/documents/search} with signer credentials and pagination.
     * @param signerId identifier of the signer who owns the code
     * @param signerAccessCode required signer access code
     * @param params optional search, status, method, envelope_id, sort, page and per-page
     * @return compact document results with pagination headers
     */
    public PaginatedResult<DocumentDetails> searchDocumentsPage(String signerId, String signerAccessCode,
            Map<String, String> params) {
        return signerDocuments(signerId, "/documents/search", params, signerAccessCodeQuery(signerAccessCode));
    }

    /**
     * {@code GET /signers/{signerId}/documents/search} with workspace credentials and pagination.
     * @param signerId identifier of a signer in the workspace
     * @param params optional search, status, method, envelope_id, tags, sort, page and per-page
     * @return compact document results with pagination headers
     */
    public PaginatedResult<DocumentDetails> searchDocumentsPageAsWorkspace(String signerId,
            Map<String, String> params) {
        return signerDocuments(signerId, "/documents/search", params, Map.of());
    }

    private PaginatedResult<DocumentDetails> signerDocuments(String signerId, String path,
            Map<String, String> params, Map<String, String> auth) {
        String sid = requireId(signerId, "Signer ID");
        Map<String, String> query = new LinkedHashMap<>(params != null ? params : Map.of());
        if (auth.isEmpty() && query.containsKey(SIGNER_ACCESS_CODE)) {
            throw new ValidationException(
                    "Workspace signer-document queries must not contain a signer access code");
        }
        query.putAll(auth);
        return httpGetList("/signers/" + sid + path, query, DocumentDetails.class);
    }

    private static Map<String, String> searchParams(String searchTerm, String envelopeId) {
        Map<String, String> params = new LinkedHashMap<>();
        if (searchTerm != null && !searchTerm.isBlank()) params.put("search", searchTerm);
        if (envelopeId != null && !envelopeId.isBlank()) params.put("envelope_id", envelopeId);
        return params;
    }

    /**
     * {@code PUT /signers/documents/sign-multiple}.
     *
     * @param signerAccessCode required signer access code
     * @param documentIds one or more document identifiers
     */
    public void signMultiple(String signerAccessCode, List<String> documentIds) {
        signMultiple(signerAccessCode, documentIds, false);
    }

    /**
     * {@code PUT /signers/documents/sign-multiple} with one scroll declaration covering all listed documents.
     * @param signerAccessCode signer credential
     * @param documentIds one or more virtual assignment document identifiers
     * @param scrolledToEnd true only if the signer reached the end of every listed document
     */
    public void signMultiple(String signerAccessCode, List<String> documentIds, boolean scrolledToEnd) {
        requireDocumentIds(documentIds);
        httpPutVoid("/signers/documents/sign-multiple", Map.of("document_ids", documentIds),
                signingQuery(signerAccessCode, scrolledToEnd));
    }

    /**
     * {@code PUT /signers/documents/decline-multiple}.
     *
     * @param signerAccessCode required signer access code
     * @param documentIds one or more document identifiers
     * @param declineReason required decline reason, at most 2000 characters
     */
    public void declineMultiple(String signerAccessCode, List<String> documentIds, String declineReason) {
        requireDocumentIds(documentIds);
        requireDeclineReason(declineReason);
        Map<String, Object> body = Map.of(
                "document_ids", documentIds,
                "decline_reason", declineReason
        );
        httpPutVoid("/signers/documents/decline-multiple", body, signerAccessCodeQuery(signerAccessCode));
    }

    /**
     * {@code GET /signers/{signer_id}/documents/{document_id}/download/{artifact_name}}.
     *
     * @param signerId required signer identifier
     * @param documentId required document identifier
     * @param artifactName original, or null for original; certified artifacts require a download token
     * @param signerAccessCode required signer access code
     * @return artifact bytes
     */
    public byte[] downloadDocument(String signerId, String documentId, String artifactName,
            String signerAccessCode) {
        return httpGetBinary(artifactPath(signerId, documentId, artifactName),
                signerAccessCodeQuery(signerAccessCode));
    }

    /**
     * Legacy {@code GET /signers/{signerId}/documents/{documentId}/download/{artifactName}} overload.
     * Current servers redirect this no-code route to an expired-link page, which raises ApiException.
     * Use downloadCertifiedCopy with the bearer token delivered to the signer.
     *
     * @param signerId required signer identifier
     * @param documentId required document identifier
     * @param artifactName artifact name, or {@code null} for {@code original}
     * @return artifact bytes
     * @deprecated the route authenticates only with a signer access code; use
     *             {@link #downloadDocument(String, String, String, String)} or {@link #downloadCertifiedCopy}
     */
    @Deprecated
    public byte[] downloadDocument(String signerId, String documentId, String artifactName) {
        return httpGetBinary(artifactPath(signerId, documentId, artifactName));
    }

    private String artifactPath(String signerId, String documentId, String artifactName) {
        String sid = requireId(signerId, "Signer ID");
        String docId = requireId(documentId, "Document ID");
        String artifact = requireId(artifactName != null ? artifactName : "original", "Artifact name");
        return "/signers/" + sid + "/documents/" + docId + "/download/" + artifact;
    }

    private Map<String, String> signatureQuery(String signerAccessCode, String type, Boolean reuse) {
        Map<String, String> params = new LinkedHashMap<>();
        params.putAll(signerAccessCodeQuery(signerAccessCode));
        params.put("type", type);
        if (reuse != null) {
            params.put("reuse", String.valueOf(reuse));
        }
        return params;
    }

    private String resolveSignatureType(String type) {
        if (type == null || type.isBlank()) return "signature";
        if (!"signature".equals(type) && !"initial".equals(type)) {
            throw new ValidationException("Signature type must be 'signature' or 'initial'");
        }
        return type;
    }

    private static final byte[] PNG_SIGNATURE = {(byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A};
    private static final byte[] JPEG_SIGNATURE = {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF};

    private static MediaType detectImageMediaType(byte[] bytes) {
        if (startsWith(bytes, JPEG_SIGNATURE)) return JPEG;
        if (startsWith(bytes, PNG_SIGNATURE)) return PNG;
        throw new ValidationException("Signature image must be PNG or JPEG");
    }

    private static boolean startsWith(byte[] bytes, byte[] prefix) {
        return bytes.length >= prefix.length && Arrays.equals(bytes, 0, prefix.length, prefix, 0, prefix.length);
    }

    /**
     * {@code GET /sign} with envelope navigation. Closed codes return limited identity and copy availability.
     * @param signerAccessCode required signer credential
     * @param hasAcceptedTerms optional terms acceptance
     * @param expand optional comma-separated {@code envelope} and {@code require_scroll_to_end} expansions
     * @param documentId optional other document of the signer's envelope
     * @return signer document view
     */
    public DocumentDetails getSign(String signerAccessCode, Boolean hasAcceptedTerms,
                                   String expand, String documentId) {
        Map<String, String> query = new LinkedHashMap<>(signerAccessCodeQuery(signerAccessCode));
        if (hasAcceptedTerms != null) query.put("has_accepted_terms", hasAcceptedTerms.toString());
        if (expand != null) query.put("expand", expand);
        if (documentId != null) query.put("document_id", requireId(documentId, "Document ID"));
        return httpGet("/sign", query, DocumentDetails.class);
    }

    /**
     * {@code POST /verify}. Verifies the signer's WhatsApp code, using the same endpoint as email.
     * @param verificationCode one-time code supplied by the signer
     * @param signerAccessCode required signer credential
     * @return optional verification object, or null for the empty success response
     */
    public VerifyEmailResponse verifyWhatsapp(String verificationCode, String signerAccessCode) {
        return verifyEmail(verificationCode, signerAccessCode);
    }

    /**
     * {@code GET /sign/theme}. Uses the signer credential alone.
     * @param signerAccessCode required signer credential
     * @return signing-page branding
     */
    public AccountTheme getTheme(String signerAccessCode) {
        return httpGet("/sign/theme", signerAccessCodeQuery(signerAccessCode), AccountTheme.class);
    }

    /**
     * {@code GET /sign/logo}. Uses the signer credential alone.
     * @param signerAccessCode required signer credential
     * @return logo image bytes
     */
    public byte[] downloadLogo(String signerAccessCode) {
        return httpGetBinary("/sign/logo", signerAccessCodeQuery(signerAccessCode));
    }

    /**
     * {@code POST /sign/certified-copy}. Sends to the contact used during signing, including after code closure.
     * Email allows one request per two minutes and ten per day; WhatsApp allows one resend per request.
     * @param signerAccessCode required signer credential
     * @param documentId optional document of the same envelope
     * @return delivery and remaining availability
     */
    public CertifiedCopy requestCertifiedCopy(String signerAccessCode, String documentId) {
        return httpPost("/sign/certified-copy", documentId == null ? Map.of()
                : Map.of("document_id", requireId(documentId, "Document ID")), CertifiedCopy.class,
                signerAccessCodeQuery(signerAccessCode));
    }

    /**
     * {@code POST /sign/certified-copy} for the code's own document.
     * @param signerAccessCode required signer credential
     * @return delivery result
     */
    public CertifiedCopy requestCertifiedCopy(String signerAccessCode) {
        return requestCertifiedCopy(signerAccessCode, null);
    }

    /**
     * {@code GET /signers/downloads/{token}} or its {@code /pades} variant. No workspace credential is sent.
     * Completion links last seven days; resent links last thirty minutes. Expired-link HTML is rejected.
     * @param token bearer download token
     * @param pades whether to request the qualified PDF
     * @return certified PDF bytes
     */
    public byte[] downloadCertifiedCopy(String token, boolean pades) {
        return httpGetBinary("/signers/downloads/" + requireId(token, "Download token") + (pades ? "/pades" : ""));
    }

    /**
     * {@code POST /signers/downloads/{token}/resend}. Sends a new link using an existing, even expired, token.
     * No workspace credential is sent. Copy-receiver links cannot request a resend.
     * @param token bearer download token
     * @return delivery result
     */
    public CertifiedCopy resendCertifiedCopy(String token) {
        return httpPost("/signers/downloads/" + requireId(token, "Download token") + "/resend", null,
                CertifiedCopy.class);
    }
}
