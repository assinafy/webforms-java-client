package com.assinafy.sdk.resources;

import com.assinafy.sdk.AssinafyClient;
import com.assinafy.sdk.AssinafyClientOptions;
import com.assinafy.sdk.exceptions.ApiException;
import com.assinafy.sdk.exceptions.NetworkException;
import com.assinafy.sdk.exceptions.ValidationException;
import com.assinafy.sdk.models.AccountPayload;
import com.assinafy.sdk.models.Approver;
import com.assinafy.sdk.models.CollectAssignmentEntry;
import com.assinafy.sdk.models.CollectFieldPlacement;
import com.assinafy.sdk.models.ConfirmSignerDataPayload;
import com.assinafy.sdk.models.CreateAssignmentPayload;
import com.assinafy.sdk.models.CreateDocumentFromTemplateOptions;
import com.assinafy.sdk.models.CreateEnvelopePayload;
import com.assinafy.sdk.models.CreateFieldPayload;
import com.assinafy.sdk.models.CreateSignerPayload;
import com.assinafy.sdk.models.CreateTagPayload;
import com.assinafy.sdk.models.DisplaySettings;
import com.assinafy.sdk.models.EnvelopeDocumentPayload;
import com.assinafy.sdk.models.ListDispatchesParams;
import com.assinafy.sdk.models.NotificationPolicy;
import com.assinafy.sdk.models.PushPreferences;
import com.assinafy.sdk.models.SignerRef;
import com.assinafy.sdk.models.TemplateSigner;
import com.assinafy.sdk.models.UpdateEnvelopePayload;
import com.assinafy.sdk.models.UpdateSignerPayload;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import okhttp3.mockwebserver.MockResponse;
import okhttp3.mockwebserver.MockWebServer;
import okhttp3.mockwebserver.RecordedRequest;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ExtendedOperationsTest {
    private static final ObjectMapper JSON = new ObjectMapper();
    private MockWebServer server;
    private AssinafyClient client;

    @BeforeEach
    void setUp() throws IOException {
        server = new MockWebServer();
        server.start();
        client = new AssinafyClient(new AssinafyClientOptions().setBaseUrl(server.url("/v1").toString())
                .setApiKey("test-key").setToken("test-bearer").setAccountId("acc").setTimeoutMs(1000));
    }

    @AfterEach
    void tearDown() throws IOException { server.shutdown(); }

    private void ok(String data) {
        server.enqueue(new MockResponse().setHeader("Content-Type", "application/json")
                .setBody("{\"status\":200,\"data\":" + data + "}"));
    }

    private RecordedRequest request(String method, String path) throws InterruptedException {
        RecordedRequest request = server.takeRequest();
        assertThat(request.getMethod()).isEqualTo(method);
        assertThat(request.getPath()).isEqualTo("/v1" + path);
        return request;
    }

    private JsonNode body(RecordedRequest request) throws IOException {
        return JSON.readTree(request.getBody().readUtf8());
    }

    private EnvelopeDocumentPayload document() {
        return new EnvelopeDocumentPayload().setId("doc").setSignerIds(List.of("signer"));
    }

    private CreateEnvelopePayload envelope() {
        return new CreateEnvelopePayload().setName("Agreement").setDocuments(List.of(document()))
                .setSigners(List.of(SignerRef.of("signer").setVerificationMethod("Email")
                        .setNotificationMethods(List.of("Email"))));
    }

    @Test
    void createsEnvelopeWithExactPayloadAndIdempotencyHeader() throws Exception {
        ok("""
                {"id":"env","name":"Agreement","documents":[{"id":"doc","position":1,
                  "name":"contract.pdf","status":"pending_signature","artifacts":{"original":"https://example.com"},
                  "signers":[{"id":"signer","completed":false,"signed_at":null}]}],
                 "counts":{"pending_signature":1},"signing_urls":[{"signer_id":"signer","url":null,"embedded":true}]}
                """);
        var payload = envelope().setMaxTotalCredits(new BigDecimal("1.25")).setReminder("weekly")
                .setRequireSignatureImage(true);
        payload.getSigners().getFirst().setEmbedded(true).setSignAs("Witness");
        var result = client.envelopes.create(payload, "creation-1", "other");
        RecordedRequest sent = request("POST", "/accounts/other/envelopes");
        assertThat(sent.getHeader("Idempotency-Key")).isEqualTo("creation-1");
        assertThat(sent.getHeader("X-Api-Key")).isEqualTo("test-key");
        assertThat(body(sent)).isEqualTo(JSON.readTree("""
                {"name":"Agreement","max_total_credits":1.25,"reminder":"weekly","require_signature_image":true,
                 "signers":[{"id":"signer","verification_method":"Email","notification_methods":["Email"],
                             "embedded":true,"sign_as":"Witness"}],"documents":[{"id":"doc","signer_ids":["signer"]}]}
                """));
        assertThat(result.documents().getFirst().signers().getFirst().completed()).isFalse();
        assertThat(result.counts()).containsEntry("pending_signature", 1);
        assertThat(result.signingUrls().getFirst().getEmbedded()).isTrue();
    }

    @Test
    void envelopeListEstimateGetUpdateAndDeleteContracts() throws Exception {
        server.enqueue(new MockResponse().setHeader("Content-Type", "application/json")
                .setHeader("X-Pagination-Total-Count", "2").setBody("{\"status\":200,\"data\":[{\"id\":\"env\"}]}"));
        assertThat(client.envelopes.list(Map.of("page", "2"), "other").getMeta().getTotal()).isEqualTo(2);
        request("GET", "/accounts/other/envelopes?page=2");
        ok("{\"total_credits\":1.25}");
        assertThat(client.envelopes.estimateCost(envelope().setReminder("daily").setRequireSignatureImage(true))
                .getTotalCredits()).isEqualTo(1.25);
        JsonNode estimate = body(request("POST", "/accounts/acc/envelopes/estimate-cost"));
        assertThat(estimate.path("documents")).hasSize(1);
        assertThat(estimate.path("reminder").asText()).isEqualTo("daily");
        assertThat(estimate.required("require_signature_image").booleanValue()).isTrue();
        ok("{\"id\":\"env\"}");
        assertThat(client.envelopes.get("env").id()).isEqualTo("env");
        request("GET", "/accounts/acc/envelopes/env");
        ok("{\"id\":\"env\",\"message\":null}");
        client.envelopes.update("env", new UpdateEnvelopePayload().setMessage(null));
        assertThat(body(request("PATCH", "/accounts/acc/envelopes/env")))
                .isEqualTo(JSON.readTree("{\"message\":null}"));
        ok("[]");
        client.envelopes.delete("env");
        request("DELETE", "/accounts/acc/envelopes/env");
    }

    @Test
    void envelopeActivitiesDownloadsCancelResendAndDocumentMembership() throws Exception {
        ok("[{\"id\":9,\"event\":\"signer_signed_document\",\"document_id\":\"doc\",\"document_name\":\"a.pdf\"}]");
        assertThat(client.envelopes.activities("env", Map.of("page", "2")).getData().getFirst().getDocumentId())
                .isEqualTo("doc");
        request("GET", "/accounts/acc/envelopes/env/activities?page=2");
        server.enqueue(new MockResponse().setHeader("Content-Type", "application/zip").setBody("zip-bytes"));
        assertThat(client.envelopes.download("env", "bundle")).isEqualTo("zip-bytes".getBytes(java.nio.charset.StandardCharsets.UTF_8));
        request("GET", "/accounts/acc/envelopes/env/download/bundle");
        ok("[{\"id\":\"doc\",\"status\":\"rejected_by_user\",\"cancelled\":true}]");
        assertThat(client.envelopes.cancel("env").getFirst().cancelled()).isTrue();
        request("PUT", "/accounts/acc/envelopes/env/cancel");
        ok("{\"is_sent\":true,\"envelope_id\":\"env\",\"signer_id\":\"signer\"}");
        assertThat(client.envelopes.resend("env", "signer").isSent()).isTrue();
        request("PUT", "/accounts/acc/envelopes/env/signers/signer/resend");
        ok("{\"id\":\"env\"}");
        client.envelopes.addDocument("env", document().setMaxTotalCredits(new BigDecimal("2.5")));
        assertThat(body(request("POST", "/accounts/acc/envelopes/env/documents")))
                .isEqualTo(JSON.readTree("{\"id\":\"doc\",\"signer_ids\":[\"signer\"],\"max_total_credits\":2.5}"));
        ok("{\"id\":\"env\"}");
        assertThat(client.envelopes.removeDocument("env", "doc").id()).isEqualTo("env");
        request("DELETE", "/accounts/acc/envelopes/env/documents/doc");
    }

    @Test
    void envelopeCollectionsNormalizeNullAndMutationsAreNeverReplayed() throws Exception {
        ok("null");
        assertThat(client.envelopes.list().getData()).isEmpty();
        request("GET", "/accounts/acc/envelopes");
        ok("null");
        assertThat(client.envelopes.cancel("env")).isEmpty();
        request("PUT", "/accounts/acc/envelopes/env/cancel");
        server.enqueue(new MockResponse().setResponseCode(503).setHeader("Retry-After", "0"));
        assertThatThrownBy(() -> client.envelopes.create(envelope(), "same-key")).isInstanceOf(ApiException.class);
        assertThat(server.getRequestCount()).isEqualTo(3);
    }

    @Test
    void invalidEnvelopeInputsFailBeforeNetwork() {
        assertThatThrownBy(() -> client.envelopes.get("../escape")).isInstanceOf(ValidationException.class);
        assertThatThrownBy(() -> client.envelopes.create(envelope().setName("<script>")))
                .isInstanceOf(ValidationException.class);
        assertThatThrownBy(() -> client.envelopes.create(envelope().setDocuments(List.of())))
                .isInstanceOf(ValidationException.class);
        var payload = envelope();
        payload.getSigners().getFirst().setStep(1);
        assertThatThrownBy(() -> client.envelopes.create(payload)).isInstanceOf(ValidationException.class);
        assertThatThrownBy(() -> client.envelopes.update("env", new UpdateEnvelopePayload()))
                .isInstanceOf(ValidationException.class);
        assertThatThrownBy(() -> client.envelopes.update("env", new UpdateEnvelopePayload().setName(null)))
                .isInstanceOf(ValidationException.class);
        assertThatThrownBy(() -> client.envelopes.update("env", new UpdateEnvelopePayload().setName("a<b")))
                .isInstanceOf(ValidationException.class);
        var ceiling = envelope().setDocuments(List.of(document().setMaxTotalCredits(java.math.BigDecimal.ONE)));
        assertThatThrownBy(() -> client.envelopes.create(ceiling)).isInstanceOf(ValidationException.class);
        assertThatThrownBy(() -> client.envelopes.create(envelope(), "bad\r\nHeader: x"))
                .isInstanceOf(ValidationException.class);
        assertThat(server.getRequestCount()).isZero();
    }

    @Test
    void embedOriginCrudAndSessionMintingUseWorkspaceCredentials() throws Exception {
        ok("[{\"id\":\"origin\",\"origin\":\"https://example.com\"}]");
        assertThat(client.embed.listOrigins().getFirst().origin()).isEqualTo("https://example.com");
        request("GET", "/accounts/acc/embed-origins");
        ok("{\"id\":\"origin\",\"origin\":\"https://example.com\"}");
        client.embed.addOrigin("https://example.com");
        assertThat(body(request("POST", "/accounts/acc/embed-origins")))
                .isEqualTo(JSON.readTree("{\"origin\":\"https://example.com\"}"));
        ok("{\"id\":\"origin\"}");
        client.embed.updateOrigin("origin", "http://localhost:3000");
        assertThat(body(request("PUT", "/accounts/acc/embed-origins/origin")).path("origin").asText())
                .isEqualTo("http://localhost:3000");
        ok("[]");
        client.embed.deleteOrigin("origin");
        request("DELETE", "/accounts/acc/embed-origins/origin");
        ok("{\"url\":\"https://example.com/bearer-secret\",\"expires_at\":\"2026-11-11T12:05:00Z\"}");
        var session = client.embed.createSession("doc", "asg", "signer");
        assertThat(session.toString()).doesNotContain("bearer-secret");
        assertThat(request("POST", "/documents/doc/assignments/asg/signers/signer/embed-sessions")
                .getHeader("X-Api-Key")).isEqualTo("test-key");
    }

    @Test
    void embedExchangeAndDownloadTokensNeverCarryWorkspaceCredentials() throws Exception {
        ok("{\"signer_access_code\":\"secret-code\",\"signer_id\":\"signer\",\"embed_origins\":[\"https://example.com\"]}");
        var result = client.embed.exchange("d".repeat(64), "https://example.com");
        assertThat(result.signerAccessCode()).isEqualTo("secret-code");
        assertThat(result.toString()).doesNotContain("secret-code");
        var exchange = request("POST", "/embed/sessions/" + "d".repeat(64) + "/exchange");
        assertNoWorkspaceAuth(exchange);
        assertThat(body(exchange)).isEqualTo(JSON.readTree("{\"parent_origin\":\"https://example.com\"}"));
        server.enqueue(new MockResponse().setHeader("Content-Type", "application/pdf").setBody("pdf"));
        client.signerSelf.downloadCertifiedCopy("download-token", true);
        assertNoWorkspaceAuth(request("GET", "/signers/downloads/download-token/pades"));
        ok("{\"available\":true,\"notification_method\":\"Email\",\"sent_to\":\"s***@example.com\"}");
        assertThat(client.signerSelf.resendCertifiedCopy("download-token").sentTo()).isEqualTo("s***@example.com");
        assertNoWorkspaceAuth(request("POST", "/signers/downloads/download-token/resend"));
    }

    private static void assertNoWorkspaceAuth(RecordedRequest sent) {
        assertThat(sent.getHeader("X-Api-Key")).isNull();
        assertThat(sent.getHeader("Authorization")).isNull();
    }

    @Test
    void rejectsUnsafeEmbedOriginsAndNormalizesEmptyCollections() throws Exception {
        for (String origin : List.of("https://example.com/path", "https://example.com?q=x", "https://a@b.com",
                "http://example.com", "https://*.example.com", "https://example.com#fragment")) {
            assertThatThrownBy(() -> client.embed.addOrigin(origin)).isInstanceOf(ValidationException.class);
        }
        assertThat(server.getRequestCount()).isZero();
        ok("null");
        assertThat(client.embed.listOrigins()).isEmpty();
    }

    @Test
    void readsUsageSigningFeaturesAndUpdatesPolicyWithoutResponseOnlyFields() throws Exception {
        ok("{\"plan\":\"Pro\",\"balances\":{\"credits\":{\"balance\":1.25,\"limit\":null,\"spent\":2}}}");
        assertThat(client.accounts.usage().balances().get("credits").balance()).isEqualByComparingTo("1.25");
        request("GET", "/accounts/acc/usage");
        ok("{\"id\":\"acc\",\"signing_features\":{\"DigitalCertificate\":true,\"Embed\":false}}");
        assertThat(client.accounts.get(Map.of("expand", "signing_features"), null).getSigningFeatures())
                .containsEntry("DigitalCertificate", true);
        request("GET", "/accounts/acc?expand=signing_features");
        ok("{\"editable\":true,\"owners_receive_all\":false,\"events\":{\"SignerViewed\":false}}");
        var policy = client.accounts.getNotificationPolicy();
        assertThat(policy.getEditable()).isTrue();
        request("GET", "/accounts/acc/notification-policy");
        ok("{\"editable\":true,\"owners_receive_all\":true,\"events\":{\"SignerViewed\":false}}");
        client.accounts.updateNotificationPolicy(policy.setOwnersReceiveAll(true));
        assertThat(body(request("PUT", "/accounts/acc/notification-policy")))
                .isEqualTo(JSON.readTree("{\"owners_receive_all\":true,\"events\":{\"SignerViewed\":false}}"));
        assertThatThrownBy(() -> client.accounts.updateNotificationPolicy(new NotificationPolicy().setEditable(true)))
                .isInstanceOf(ValidationException.class);
    }

    @Test
    void personalPushPreferencesArePartialAndSeparateFromEmail() throws Exception {
        ok("{\"SignerViewed\":true,\"DocumentCompleted\":true}");
        assertThat(client.users.getPushPreferences().getSignerViewed()).isTrue();
        request("GET", "/users/self/push-preferences");
        ok("{\"SignerViewed\":false,\"DocumentCompleted\":true}");
        client.users.updatePushPreferences(new PushPreferences().setSignerViewed(false));
        assertThat(body(request("PUT", "/users/self/push-preferences")))
                .isEqualTo(JSON.readTree("{\"SignerViewed\":false}"));
        assertThatThrownBy(() -> client.users.updatePushPreferences(new PushPreferences()))
                .isInstanceOf(ValidationException.class);
    }

    @Test
    void webhookRotationPreservesGraceMetadataAndTestDeliveryDuration() throws Exception {
        ok("{\"secret\":\"whsec_test-secret\",\"previous_secret_expires_at\":\"2026-11-12T12:00:00Z\"}");
        var rotation = client.webhooks.rotateEndpointSecret("endpoint", true);
        assertThat(rotation.previousSecretExpiresAt()).isEqualTo("2026-11-12T12:00:00Z");
        assertThat(rotation.toString()).doesNotContain("whsec_test-secret");
        assertThat(body(request("POST", "/accounts/acc/webhooks/endpoints/endpoint/secret/rotate")))
                .isEqualTo(JSON.readTree("{\"keep_previous\":true}"));
        ok("{\"id\":\"dispatch\",\"duration_ms\":123,\"event\":\"webhook_test\"}");
        assertThat(client.webhooks.testEndpoint("endpoint").getDurationMs()).isEqualTo(123L);
        request("POST", "/accounts/acc/webhooks/endpoints/endpoint/test");
    }

    @Test
    void signingSuccessArraysAndWhatsappConfirmationAreAccepted() throws Exception {
        ok("[]");
        assertThat(client.signerSelf.verifyEmail("123456", "code")).isNull();
        assertThat(body(request("POST", "/verify?signer-access-code=code")))
                .isEqualTo(JSON.readTree("{\"verification-code\":\"123456\"}"));
        ok("[]");
        assertThat(client.signerSelf.verifyWhatsapp("654321", "code")).isNull();
        assertNoWorkspaceAuth(request("POST", "/verify?signer-access-code=code"));
        ok("[]");
        assertThat(client.signerSelf.confirmSignerData("doc", "code", new ConfirmSignerDataPayload()
                .setWhatsappPhoneNumber("+5548999990000").setHasAcceptedTerms(true))).isNull();
        assertThat(body(request("PUT", "/documents/doc/signers/confirm-data?signer-access-code=code")))
                .isEqualTo(JSON.readTree("{\"whatsapp_phone_number\":\"+5548999990000\",\"has_accepted_terms\":true}"));
        ok("[123]");
        assertThatThrownBy(() -> client.signerSelf.verifyEmail("123456", "code"))
                .isInstanceOf(NetworkException.class);
    }

    @Test
    void pricesAndSendsTheSameReviewersAndHandoffSettings() throws Exception {
        var payload = new CreateAssignmentPayload().setSignerIds(List.of("s")).setAllowHandoff(true)
                .setApprovers(List.of(new Approver("a", null), new Approver("b", "Whatsapp")));
        var expected = JSON.readTree("""
                {"method":"virtual","signers":[{"id":"s"}],"allow_handoff":true,
                 "approvers":[{"id":"a"},{"id":"b","verification_method":"Whatsapp"}]}
                """);
        ok("{}");
        client.assignments.estimateCost("d", payload);
        assertThat(body(request("POST", "/documents/d/assignments/estimate-cost"))).isEqualTo(expected);
        ok("{}");
        client.assignments.create("d", payload);
        assertThat(body(request("POST", "/documents/d/assignments"))).isEqualTo(expected);
        ok("{}");
        client.assignments.schedule("d", payload, "2027-02-01T10:00:00Z");
        var scheduled = (ObjectNode) body(request("POST", "/documents/d/scheduled-sends"));
        assertThat(scheduled.remove("send_at").asText()).isEqualTo("2027-02-01T10:00:00Z");
        assertThat(scheduled).isEqualTo(expected);

        ok("{}");
        client.envelopes.estimateCost(envelope().setAllowHandoff(true));
        assertThat(body(request("POST", "/accounts/acc/envelopes/estimate-cost"))
                .required("allow_handoff").booleanValue()).isTrue();
        ok("{}");
        client.envelopes.create(envelope().setAllowHandoff(false));
        assertThat(body(request("POST", "/accounts/acc/envelopes"))
                .required("allow_handoff")).isEqualTo(JSON.readTree("false"));
    }

    @Test
    void verifiedApproverReadsRoleAndApprovesWithBodyDeclaration() throws Exception {
        ok("""
                {"role":"approver","handoff":null}
                """);
        var workflow = client.signerSelf.getWorkflow("review");
        assertThat(workflow.role()).isEqualTo("approver");
        assertThat(workflow.handoff()).isNull();
        assertNoWorkspaceAuth(request("GET", "/signers/workflow?signer-access-code=review"));
        ok("""
                {"current_signer":{"role":"approver"}}
                """);
        var signer = client.signerSelf.getSign("review").getCurrentSigner();
        assertThat(signer.getRole()).isEqualTo("approver");
        assertThat(signer.getAllowHandoff()).isNull();
        assertNoWorkspaceAuth(request("GET", "/sign?signer-access-code=review"));
        ok("[]");
        client.signerSelf.approve("review", true);
        var sent = request("POST", "/signers/approve?signer-access-code=review");
        assertNoWorkspaceAuth(sent);
        assertThat(body(sent)).isEqualTo(JSON.readTree("{\"scrolled_to_end\":true}"));
    }

    @Test
    void handoffPreservesPendingOrderAndOnlySendsContactFields() throws Exception {
        ok("""
                {"role":"signer","handoff":{"documents":[{"id":"b","name":"B"},{"id":"a","name":"A"}],
                 "channels":["Email"],"credits":0}}
                """);
        var scope = client.signerSelf.getWorkflow("code").handoff();
        assertThatThrownBy(() -> scope.documents().clear()).isInstanceOf(UnsupportedOperationException.class);
        assertNoWorkspaceAuth(request("GET", "/signers/workflow?signer-access-code=code"));
        assertThat(scope.documents().getFirst().name()).isEqualTo("B");
        assertThat(scope.channels()).containsExactly("Email");
        ok("[]");
        client.signerSelf.handoff("code", scope.documentIds(),
                new CreateSignerPayload("New Contact", "new@example.com").setGovernmentId("omit"), "Delegate");
        var sent = request("POST", "/signers/handoff?signer-access-code=code");
        assertNoWorkspaceAuth(sent);
        assertThat(body(sent)).isEqualTo(JSON.readTree("""
                {"document_ids":["b","a"],"full_name":"New Contact","email":"new@example.com","reason":"Delegate"}
                """));

        server.enqueue(new MockResponse().setResponseCode(409).setBody("{\"status\":409}"));
        var phone = new CreateSignerPayload("Recipient").setWhatsappPhoneNumber("+5511999990000");
        assertThatThrownBy(() -> client.signerSelf.handoff("code", List.of("b"), phone, "Delegate"))
                .isInstanceOfSatisfying(ApiException.class, e -> assertThat(e.getStatusCode()).isEqualTo(409));
        var stale = request("POST", "/signers/handoff?signer-access-code=code");
        assertNoWorkspaceAuth(stale);
        assertThat(body(stale)).isEqualTo(JSON.readTree("""
                {"document_ids":["b"],"full_name":"Recipient","whatsapp_phone_number":"+5511999990000",
                 "reason":"Delegate"}
                """));
    }

    @Test
    void senderReplacementUsesWorkspaceAndExactPreviewCeiling() throws Exception {
        String path = "/documents/d/signers/old/replacement";
        ok("""
                {"documents":[{"id":"d","name":"Terms"}],"channels":["Whatsapp"],"credits":0.45}
                """);
        var preview = client.assignments.previewReplacement("d", "old");
        assertThat(request("GET", path).getHeader("X-Api-Key")).isEqualTo("test-key");
        assertThat(preview.credits()).isEqualByComparingTo("0.45");
        ok("[]");
        client.assignments.replaceSigner("d", "old", preview.documentIds(), "new", "Role change", preview.credits());
        var sent = request("POST", path);
        assertThat(sent.getHeader("X-Api-Key")).isEqualTo("test-key");
        assertThat(body(sent)).isEqualTo(JSON.readTree("""
                {"document_ids":["d"],"signer_id":"new","reason":"Role change","max_total_credits":0.45}
                """));
        server.enqueue(new MockResponse().setBody("{\"status\":409,\"message\":\"Changed\"}"));
        assertThatThrownBy(() -> client.assignments.replaceSigner("d", "old", List.of("d"), "new", "Why", null))
                .isInstanceOfSatisfying(ApiException.class, e -> assertThat(e.getStatusCode()).isEqualTo(409));
        assertThat(body(request("POST", path)).has("max_total_credits")).isFalse();
    }

    @Test
    void closedHandoffAndTransientApprovalErrorsAreNotReplayed() throws Exception {
        ok("""
                {"current_signer":{"allow_handoff":true}}
                """);
        assertThat(client.signerSelf.getSign("code").getCurrentSigner().getAllowHandoff()).isTrue();
        assertNoWorkspaceAuth(request("GET", "/sign?signer-access-code=code"));
        server.enqueue(new MockResponse().setResponseCode(410).setBody("{\"status\":410}"));
        assertThatThrownBy(() -> client.signerSelf.getWorkflow("code"))
                .isInstanceOfSatisfying(ApiException.class, e -> assertThat(e.getStatusCode()).isEqualTo(410));
        assertNoWorkspaceAuth(request("GET", "/signers/workflow?signer-access-code=code"));
        server.enqueue(new MockResponse().setResponseCode(503).setHeader("Retry-After", "0"));
        assertThatThrownBy(() -> client.signerSelf.approve("review", false))
                .isInstanceOfSatisfying(ApiException.class, e -> assertThat(e.getStatusCode()).isEqualTo(503));
        var sent = request("POST", "/signers/approve?signer-access-code=review");
        assertNoWorkspaceAuth(sent);
        assertThat(body(sent)).isEqualTo(JSON.readTree("{\"scrolled_to_end\":false}"));
        assertThat(server.getRequestCount()).isEqualTo(3);
    }

    @Test
    void invalidReviewersAndTransfersFailBeforeSending() {
        var payload = new CreateAssignmentPayload().setSignerIds(List.of("s"));
        var reviewer = new Approver("a", null);
        for (var reviewers : List.of(List.of(reviewer, reviewer), List.of(new Approver("s", "Email")),
                List.of(new Approver("a", "DigitalCertificate")), List.of(new Approver(" ", null)))) {
            assertThatThrownBy(() -> client.assignments.estimateCost("d", payload.setApprovers(reviewers)))
                    .isInstanceOf(ValidationException.class);
        }
        assertThatThrownBy(() -> client.assignments.estimateCost("d", payload.setApprovers(List.of(reviewer))
                .setSigners(List.of(new SignerRef())))).isInstanceOf(ValidationException.class);
        assertThatThrownBy(() -> client.signerSelf.getWorkflow(" ")).isInstanceOf(ValidationException.class);
        assertThatThrownBy(() -> client.signerSelf.approve(null, false)).isInstanceOf(ValidationException.class);
        var contact = new CreateSignerPayload("Name", "new@example.com");
        assertThatThrownBy(() -> client.signerSelf.handoff("", List.of("d"), contact, "Why"))
                .isInstanceOf(ValidationException.class);
        assertThatThrownBy(() -> client.signerSelf.handoff("c", List.of("d"), new CreateSignerPayload("N"), "Why"))
                .isInstanceOf(ValidationException.class);
        assertThatThrownBy(() -> client.signerSelf.handoff("c", List.of("d"), contact, "x".repeat(256)))
                .isInstanceOf(ValidationException.class);
        assertThatThrownBy(() -> client.assignments.previewReplacement("d", ".."))
                .isInstanceOf(ValidationException.class);
        assertThatThrownBy(() -> client.assignments.replaceSigner("d", "s", List.of("d"), "t", "Why",
                new BigDecimal("-0.01"))).isInstanceOf(ValidationException.class);
        assertThatThrownBy(() -> client.assignments.replaceSigner("d", "s", List.of(), "t", "Why", null))
                .isInstanceOf(ValidationException.class);
        assertThat(server.getRequestCount()).isZero();
    }

    @Test
    void scrollDeclarationIsExplicitAndUsesOnlySignerCredentials() throws Exception {
        ok("{\"id\":\"d\",\"require_scroll_to_end\":true}");
        var view = client.signerSelf.getSign("code", null, "require_scroll_to_end", null);
        assertThat(view.getRequireScrollToEnd()).isTrue();
        var read = server.takeRequest();
        assertThat(read.getMethod()).isEqualTo("GET");
        assertThat(read.getRequestUrl().encodedPath()).isEqualTo("/v1/sign");
        assertThat(read.getRequestUrl().queryParameter("expand")).isEqualTo("require_scroll_to_end");
        assertThat(read.getRequestUrl().queryParameter("signer-access-code")).isEqualTo("code");
        assertNoWorkspaceAuth(read);
        String path = "/documents/d/assignments/a?signer-access-code=code";
        server.enqueue(new MockResponse().setResponseCode(400)
                .setBody("{\"status\":400,\"code\":\"ScrollToEndRequired\",\"message\":\"Scroll first\"}"));
        assertThatThrownBy(() -> client.assignments.signEntries("d", "a", "code", List.of()))
                .isInstanceOfSatisfying(ApiException.class,
                        e -> assertThat(e.getCode()).isEqualTo("ScrollToEndRequired"));
        assertNoWorkspaceAuth(request("POST", path));
        ok("[]");
        client.assignments.signEntries("d", "a", "code", List.of(), true);
        var single = server.takeRequest();
        assertThat(single.getMethod()).isEqualTo("POST");
        assertThat(single.getRequestUrl().encodedPath()).isEqualTo("/v1/documents/d/assignments/a");
        assertThat(single.getBody().readUtf8()).isEqualTo("[]");
        ok("[]");
        client.signerSelf.signMultiple("code", List.of("d", "e"), true);
        var multi = server.takeRequest();
        assertThat(multi.getMethod()).isEqualTo("PUT");
        assertThat(multi.getRequestUrl().encodedPath()).isEqualTo("/v1/signers/documents/sign-multiple");
        for (var sent : List.of(single, multi)) {
            assertNoWorkspaceAuth(sent);
            assertThat(sent.getRequestUrl().queryParameter("signer-access-code")).isEqualTo("code");
            assertThat(sent.getRequestUrl().queryParameter("scrolled_to_end")).isEqualTo("true");
        }
        assertThat(body(multi)).isEqualTo(JSON.readTree("{\"document_ids\":[\"d\",\"e\"]}"));
    }

    @Test
    void closedSignerViewsBrandingAndCertifiedCopyRequestsUseOnlySignerAuth() throws Exception {
        ok("{\"id\":\"doc\",\"is_signer_access_closed\":true,\"certified_copy\":{\"available\":true,"
                + "\"notification_method\":\"Whatsapp\",\"resends_left\":1},\"envelope\":{\"id\":\"env\"}}");
        var view = client.signerSelf.getSign("code", null, "envelope", "doc");
        assertThat(view.getSignerAccessClosed()).isTrue();
        assertThat(view.getCertifiedCopy().resendsLeft()).isEqualTo(1);
        assertThat(view.getEnvelope().id()).isEqualTo("env");
        RecordedRequest signing = server.takeRequest();
        assertThat(signing.getRequestUrl().queryParameter("document_id")).isEqualTo("doc");
        assertNoWorkspaceAuth(signing);
        ok("{\"account_name\":\"Workspace\"}");
        assertThat(client.signerSelf.getTheme("code").getAccountName()).isEqualTo("Workspace");
        assertNoWorkspaceAuth(request("GET", "/sign/theme?signer-access-code=code"));
        server.enqueue(new MockResponse().setHeader("Content-Type", "image/png").setBody("png"));
        client.signerSelf.downloadLogo("code");
        assertNoWorkspaceAuth(request("GET", "/sign/logo?signer-access-code=code"));
        ok("{\"available\":false,\"notification_method\":\"Whatsapp\",\"resends_left\":0}");
        assertThat(client.signerSelf.requestCertifiedCopy("code", "doc").available()).isFalse();
        RecordedRequest copy = request("POST", "/sign/certified-copy?signer-access-code=code");
        assertNoWorkspaceAuth(copy);
        assertThat(body(copy)).isEqualTo(JSON.readTree("{\"document_id\":\"doc\"}"));
    }

    @Test
    void expiredDownloadHtmlIsNotReturnedAsPdf() {
        server.enqueue(new MockResponse().setResponseCode(302).setHeader("Location", "/expired"));
        server.enqueue(new MockResponse().setHeader("Content-Type", "text/html").setBody("<html>Expired</html>"));
        assertThatThrownBy(() -> client.signerSelf.downloadCertifiedCopy("expired-token", false))
                .isInstanceOf(ApiException.class).hasMessageContaining("HTML");
    }

    @Test
    void keyedAssignmentSendsOnlyTheHeaderAndNeverRetries() throws Exception {
        var payload = new CreateAssignmentPayload().setSignerStrings("s").setRequireSignatureImage(false);
        server.enqueue(new MockResponse().setResponseCode(503).setHeader("Retry-After", "0"));
        ok("{\"id\":\"unexpected\"}");
        assertThatThrownBy(() -> client.assignments.create("doc", payload, "Invite-A"))
                .isInstanceOfSatisfying(ApiException.class, e -> assertThat(e.getStatusCode()).isEqualTo(503));
        var sent = request("POST", "/documents/doc/assignments");
        assertThat(sent.getHeader("Idempotency-Key")).isEqualTo("Invite-A");
        assertThat(body(sent)).isEqualTo(JSON.readTree("""
                {"method":"virtual","signers":[{"id":"s"}],"require_signature_image":false}
                """));
        for (String key : List.of("bad\nkey", "   ", "\r\n", "key ", " key", "ch\u00e1ve")) {
            assertThatThrownBy(() -> client.assignments.create("doc", payload, key))
                    .isInstanceOf(ValidationException.class);
        }
        assertThat(server.getRequestCount()).isOne();
    }

    @Test
    void templateEstimateOnlyIncludesPricingFieldsAndTheImageRequirement() throws Exception {
        var options = new CreateDocumentFromTemplateOptions().setRequireSignatureImage(true)
                .setIdempotencyKey("create-only").setMessage("Invitation");
        var signers = List.of(new TemplateSigner("r", "s").setStep(1));
        ok("{\"total_credits\":0}");
        client.documents.estimateCostFromTemplate("t", signers, options, "other");
        var estimate = request("POST", "/accounts/other/templates/t/documents/estimate-cost");
        assertThat(estimate.getHeader("Idempotency-Key")).isNull();
        assertThat(body(estimate)).isEqualTo(JSON.readTree("""
                {"signers":[{"role_id":"r","step":1}],"require_signature_image":true}
                """));
        ok("{\"id\":\"doc\"}");
        client.documents.createFromTemplate("t", signers, options);
        assertThat(body(request("POST", "/accounts/acc/templates/t/documents"))).isEqualTo(JSON.readTree("""
                {"signers":[{"role_id":"r","id":"s","step":1}],"message":"Invitation",
                 "require_signature_image":true}
                """));
    }

    @Test
    void assignmentCreditCeilingEmbeddedFlagAndCertificateEstimatesAreRepresentable() throws Exception {
        ok("{\"id\":\"asg\"}");
        client.assignments.create("doc", new CreateAssignmentPayload().setMaxTotalCredits(new BigDecimal("1.25"))
                .setSigners(List.of(SignerRef.of("signer").setEmbedded(true))));
        assertThat(body(request("POST", "/documents/doc/assignments")))
                .isEqualTo(JSON.readTree("{\"method\":\"virtual\",\"max_total_credits\":1.25,"
                        + "\"signers\":[{\"id\":\"signer\",\"embedded\":true}]}"));
        ok("{\"total_credits\":2}");
        client.assignments.estimateCost("doc", new CreateAssignmentPayload().setSigners(List.of(
                new SignerRef().setVerificationMethod("DigitalCertificate"),
                new SignerRef().setVerificationMethod("DigitalCertificate"))));
        assertThat(body(request("POST", "/documents/doc/assignments/estimate-cost")))
                .isEqualTo(JSON.readTree("{\"method\":\"virtual\",\"signers\":["
                        + "{\"verification_method\":\"DigitalCertificate\"},{\"verification_method\":\"DigitalCertificate\"}]}"));
    }

    @Test
    void templateCreationCarriesCeilingEmbeddingAndIdempotencyKey() throws Exception {
        ok("{\"id\":\"doc\"}");
        client.documents.createFromTemplate("template", List.of(
                new TemplateSigner("role", "signer").setEmbedded(true).setSignAs("Buyer")),
                new CreateDocumentFromTemplateOptions().setTeamId("legal").setIdempotencyKey("template-request")
                        .setMaxTotalCredits(new BigDecimal("0.50")));
        var sent = request("POST", "/accounts/acc/templates/template/documents");
        assertThat(sent.getHeader("Idempotency-Key")).isEqualTo("template-request");
        assertThat(body(sent)).isEqualTo(JSON.readTree("{\"signers\":[{\"role_id\":\"role\",\"id\":\"signer\","
                + "\"embedded\":true,\"sign_as\":\"Buyer\"}],\"team_id\":\"legal\",\"max_total_credits\":0.50}"));
    }

    @Test
    void signerReadsOriginalPagesAndPdfWithoutWorkspaceCredentials() throws Exception {
        ok("{\"id\":\"d\",\"pages\":[{\"id\":\"p\"}],\"assignment\":{\"id\":\"a\",\"items\":[]}}");
        var doc = client.documents.detailsAsSigner("d", "code");
        assertThat(doc.getAssignment().getId()).isEqualTo("a");
        assertNoWorkspaceAuth(request("GET", "/documents/d?signer-access-code=code"));
        for (String mime : List.of("image/png", "image/png", "application/pdf")) {
            server.enqueue(new MockResponse().setHeader("Content-Type", mime).setBody("bytes"));
        }
        assertThat(client.documents.thumbnailAsSigner("d", "code")).hasSize(5);
        String pageId = doc.getPages().getFirst().getId();
        assertThat(client.documents.downloadPageAsSigner("d", pageId, "code")).hasSize(5);
        assertThat(client.documents.downloadOriginalAsSigner("d", "code")).hasSize(5);
        for (String path : List.of("thumbnail", "pages/p/download", "download/original")) {
            assertNoWorkspaceAuth(request("GET", "/documents/d/" + path + "?signer-access-code=code"));
        }
        assertThatThrownBy(() -> client.documents.detailsAsSigner("d", null))
                .isInstanceOf(ValidationException.class);
        assertThatThrownBy(() -> client.documents.downloadPageAsSigner("d", "..", "code"))
                .isInstanceOf(ValidationException.class);
        assertThatThrownBy(() -> client.documents.thumbnailAsSigner("d", " "))
                .isInstanceOf(ValidationException.class);
        assertThatThrownBy(() -> client.documents.downloadOriginalAsSigner("d", ""))
                .isInstanceOf(ValidationException.class);
        assertThat(server.getRequestCount()).isEqualTo(4);
    }

    @Test
    void compactSignerSearchSupportsFiltersAndKeepsCredentialsSeparate() throws Exception {
        var params = Map.of("status", "pending_signature", "method", "virtual", "sort", "-updated_at",
                "search", "invoice", "page", "2", "perPage", "5", "signer-access-code", "ignored");
        server.enqueue(new MockResponse().setHeader("X-Pagination-Current-Page", "2")
                .setBody("{\"status\":200,\"data\":[{\"id\":\"d\"}]}"));
        var page = client.signerSelf.searchDocumentsPage("s", "code", params);
        assertThat(page.getMeta().getCurrentPage()).isEqualTo(2);
        assertThat(page.getData().getFirst().getId()).isEqualTo("d");
        var sent = server.takeRequest();
        assertNoWorkspaceAuth(sent);
        assertThat(sent.getRequestUrl().encodedPath()).isEqualTo("/v1/signers/s/documents/search");
        assertThat(sent.getRequestUrl().queryParameterValues("signer-access-code")).containsExactly("code");
        assertThat(sent.getPath()).contains("per-page=5", "page=2", "method=virtual", "sort=-updated_at",
                "search=invoice", "status=pending_signature");
        ok("null");
        assertThat(client.signerSelf.searchDocumentsPageAsWorkspace("s", Map.of("tags", "t")).getData()).isEmpty();
        assertThat(request("GET", "/signers/s/documents/search?tags=t").getHeader("X-Api-Key"))
                .isEqualTo("test-key");
        assertThatThrownBy(() -> client.signerSelf.searchDocumentsPageAsWorkspace("s", params))
                .isInstanceOf(ValidationException.class);
        assertThatThrownBy(() -> client.signerSelf.searchDocumentsPage("s", " ", params))
                .isInstanceOf(ValidationException.class);
        assertThat(server.getRequestCount()).isEqualTo(2);
    }

    @Test
    void virtualSignatureRequiresAnImageBeforeSigning() throws Exception {
        var payload = new CreateAssignmentPayload().setSignerStrings("s").setRequireSignatureImage(true);
        for (int i = 0; i < 2; i++) {
            ok("{\"id\":\"a\",\"document_id\":\"d\",\"method\":\"virtual\"}");
            assertThat(client.assignments.create("d", payload, "invite").getId()).isEqualTo("a");
            var invite = request("POST", "/documents/d/assignments");
            assertThat(invite.getHeader("Idempotency-Key")).isEqualTo("invite");
            assertThat(body(invite).required("require_signature_image").booleanValue()).isTrue();
        }
        server.enqueue(new MockResponse().setResponseCode(400)
                .setBody("{\"status\":400,\"code\":\"SignatureMissing\",\"data\":null}"));
        assertThatThrownBy(() -> client.assignments.signEntries("d", "a", "code", List.of()))
                .isInstanceOfSatisfying(ApiException.class,
                        e -> assertThat(e.getCode()).isEqualTo("SignatureMissing"));
        String path = "/documents/d/assignments/a?signer-access-code=code";
        assertNoWorkspaceAuth(request("POST", path));
        ok("[]");
        byte[] jpeg = {(byte) 0xff, (byte) 0xd8, (byte) 0xff, (byte) 0xd9};
        client.signerSelf.uploadSignature("code", jpeg, "signature", false);
        var upload = server.takeRequest();
        assertNoWorkspaceAuth(upload);
        assertThat(upload.getRequestUrl().encodedPath()).isEqualTo("/v1/signature");
        assertThat(upload.getPath()).contains("type=signature", "reuse=false", "signer-access-code=code");
        assertThat(upload.getBody().readByteArray()).isEqualTo(jpeg);
        ok("[]");
        client.assignments.signEntries("d", "a", "code", List.of());
        var signed = request("POST", path);
        assertNoWorkspaceAuth(signed);
        assertThat(signed.getBody().readUtf8()).isEqualTo("[]");
    }

    @Test
    void expandedReadsSignedRendersAndActivityPaginationAreAvailable() throws Exception {
        ok("{\"id\":\"doc\",\"envelope_id\":\"env\",\"envelope\":{\"id\":\"env\",\"name\":\"Agreement\"}}");
        assertThat(client.documents.details("doc", Map.of("expand", "envelope_id")).getEnvelopeId()).isEqualTo("env");
        request("GET", "/documents/doc?expand=envelope_id");
        ok("[]");
        assertThat(client.documents.activitiesPage("doc", Map.of("page", "2")).getData()).isEmpty();
        request("GET", "/documents/doc/activities?page=2");
        server.enqueue(new MockResponse().setHeader("Content-Type", "image/png").setBody("png"));
        client.documents.thumbnail("doc", "certificated");
        request("GET", "/documents/doc/thumbnail?artifact=certificated");
        server.enqueue(new MockResponse().setHeader("Content-Type", "image/png").setBody("png"));
        client.documents.downloadPage("doc", "page", "certificated");
        request("GET", "/documents/doc/pages/page/download?artifact=certificated");
        ok("{\"document_id\":\"doc\"}");
        client.contracts.related("doc", Map.of("expand", "document"), null);
        request("GET", "/accounts/acc/documents/doc/contract/related?expand=document");
        ok("{\"id\":\"doc\",\"envelope\":{\"id\":\"env\",\"name\":\"Agreement\"}}");
        assertThat(client.signerSelf.getCurrentDocument("signer", "code", "envelope").getEnvelope().id())
                .isEqualTo("env");
        var current = server.takeRequest();
        assertThat(current.getRequestUrl().encodedPath()).isEqualTo("/v1/signers/signer/document");
        assertThat(current.getRequestUrl().queryParameter("expand")).isEqualTo("envelope");
        assertNoWorkspaceAuth(current);
    }
    @Test
    void bearerCredentialModeSurvivesRootBaseUrlsAndSameOriginRedirects() throws Exception {
        client = new AssinafyClient(new AssinafyClientOptions().setBaseUrl(server.url("/").toString())
                .setApiKey("test-key").setAccountId("acc"));
        for (String credential : List.of("download", "signer")) {
            server.enqueue(new MockResponse().setResponseCode(302).setHeader("Location", "/expired"));
            server.enqueue(new MockResponse().setHeader("Content-Type", "text/html").setBody("<html>Expired</html>"));
            if (credential.equals("download")) {
                assertThatThrownBy(() -> client.signerSelf.downloadCertifiedCopy("token", false))
                        .isInstanceOf(ApiException.class);
            } else {
                assertThatThrownBy(() -> client.signerSelf.downloadLogo("code")).isInstanceOf(ApiException.class);
            }
            assertNoWorkspaceAuth(server.takeRequest());
            assertNoWorkspaceAuth(server.takeRequest());
        }
        ok("{\"signer_access_code\":\"code\"}");
        client.embed.exchange("d".repeat(64), null);
        assertNoWorkspaceAuth(server.takeRequest());
    }

    @Test
    void workspaceIdentityOnlySendsEditableFieldsAndOmitsNulls() throws Exception {
        String identity = """
                {"resource":"customer","id":"person","name":"Example","taxpayer_id":"sample","phone_number":"123",
                 "email":"example@example.com","municipal_inscription":"123","state_inscription":"ISENTO",
                 "company":"Example Co","created_at":"2026-01-01","updated_at":"2026-01-02",
                 "address":{"line1":"First","line2":null,"house_number":"1","neighborhood":"Centre",
                            "city":"City","state":"SP","postal_code":"12345"}}
                """;
        ok(identity);
        var saved = client.accounts.getIdentity();
        request("GET", "/accounts/acc/customer");
        assertThat(saved.resource()).isEqualTo("customer");
        assertThat(saved.id()).isEqualTo("person");
        assertThat(saved.updatedAt()).isEqualTo("2026-01-02");
        assertThat(saved.address().postalCode()).isEqualTo("12345");
        assertThat(saved.toString()).doesNotContain("example@example.com");
        ok(identity);
        assertThat(client.accounts.updateIdentity(saved, "other").taxpayerId()).isEqualTo("sample");
        assertThat(body(request("PUT", "/accounts/other/customer"))).isEqualTo(JSON.readTree("""
                {"name":"Example","taxpayer_id":"sample","phone_number":"123","email":"example@example.com",
                 "municipal_inscription":"123","state_inscription":"ISENTO","company":"Example Co",
                 "address":{"line1":"First","house_number":"1","neighborhood":"Centre",
                            "city":"City","state":"SP","postal_code":"12345"}}
                """));
        ok("{\"type\":\"custom_contract\",\"features\":[{\"id\":\"f\",\"code\":\"Embed\",\"name\":\"Embed\"}]}");
        var usage = client.accounts.usage();
        assertThat(usage.type()).isEqualTo("custom_contract");
        assertThat(usage.features().getFirst().code()).isEqualTo("Embed");
        request("GET", "/accounts/acc/usage");
    }

    @Test
    void teamLifecyclePreservesExplicitNullAndAllThreeDeletionChoices() throws Exception {
        String team = """
                {"resource":"team","id":"t","name":"Legal","visibility":"team","member_ids":["u"],
                 "created_at":"2026-12-01","updated_at":"2026-12-02"}
                """;
        String base = "/accounts/acc/teams";
        ok("null");
        assertThat(client.teams.list("other")).isEmpty();
        request("GET", "/accounts/other/teams");
        ok(team);
        var created = client.teams.create("Legal", null);
        assertThat(created.resource()).isEqualTo("team");
        assertThat(created.updatedAt()).isEqualTo("2026-12-02");
        assertThat(body(request("POST", base))).isEqualTo(JSON.readTree("{\"name\":\"Legal\"}"));
        ok("[" + team + "]");
        assertThat(client.teams.list()).containsExactly(created);
        request("GET", base);
        ok(team);
        client.teams.update("t", null, "team");
        assertThat(body(request("PUT", base + "/t"))).isEqualTo(JSON.readTree("{\"visibility\":\"team\"}"));
        ok("{\"team_id\":\"t\"}");
        assertThat(client.teams.moveDocument("d", "t").getTeamId()).isEqualTo("t");
        assertThat(body(request("PUT", "/documents/d/team"))).isEqualTo(JSON.readTree("{\"team_id\":\"t\"}"));
        ok("{\"team_id\":\"t\"}");
        assertThat(client.teams.moveEnvelope("e", "t").teamId()).isEqualTo("t");
        assertThat(body(request("PUT", "/accounts/acc/envelopes/e/team")))
                .isEqualTo(JSON.readTree("{\"team_id\":\"t\"}"));
        ok("{\"documents\":2,\"envelopes\":1,\"templates\":3}");
        var result = client.teams.move("t", null);
        assertThat(result.documents()).isEqualTo(2);
        assertThat(result.envelopes()).isEqualTo(1);
        assertThat(result.templates()).isEqualTo(3);
        assertThat(body(request("PUT", base + "/t/move"))).isEqualTo(JSON.readTree("{\"team_id\":null}"));
        for (String destination : new String[]{null, "", "next"}) {
            ok("{\"deleted\":true}");
            assertThat(client.teams.delete("t", destination)).isTrue();
            request("DELETE", base + "/t" + (destination == null ? "" : "?team_id=" + destination));
        }
    }

    @Test
    void templateFilingUsesTheSelectedWorkspaceAndCanClearTheTeam() throws Exception {
        assertThatThrownBy(() -> client.teams.moveTemplate("../t", "team")).isInstanceOf(ValidationException.class);
        assertThatThrownBy(() -> client.teams.moveTemplate("t", " ")).isInstanceOf(ValidationException.class);
        ok("{\"id\":\"t\",\"team_id\":\"legal\"}");
        assertThat(client.teams.moveTemplate("t", "legal", "other").getTeamId()).isEqualTo("legal");
        assertThat(body(request("PUT", "/accounts/other/templates/t/team")))
                .isEqualTo(JSON.readTree("{\"team_id\":\"legal\"}"));
        for (String clear : new String[]{null, ""}) {
            ok("{\"id\":\"t\",\"team_id\":null}");
            assertThat(client.teams.moveTemplate("t", clear).getTeamId()).isNull();
            assertThat(body(request("PUT", "/accounts/acc/templates/t/team")))
                    .isEqualTo(JSON.readTree("{\"team_id\":null}"));
        }
    }

    @Test
    void teamMembershipAndReachKeepFalseDistinctFromOmission() throws Exception {
        String reach = """
                {"user_id":"u","api_key":false,"oauth_grants":[{"id":"g","client":null,"workspace_wide":true}]}
                """;
        String members = "/accounts/acc/teams/t/members";
        String access = "/accounts/acc/members/u/credentials";
        ok("{\"team\":{\"id\":\"t\",\"member_ids\":[\"u\"]},\"credentials\":[" + reach + "]}");
        var added = client.teams.addMembers("t", List.of("u"));
        assertThat(added.team().memberIds()).containsExactly("u");
        assertThat(body(request("POST", members))).isEqualTo(JSON.readTree("{\"user_ids\":[\"u\"]}"));
        ok(reach);
        var settings = client.teams.getCredentialReach("u");
        assertThat(added.credentials()).containsExactly(settings);
        assertThat(settings.oauthGrants().getFirst().workspaceWide()).isTrue();
        request("GET", access);
        ok(reach);
        client.teams.setCredentialReach("u", false, Map.of("g", true));
        assertThat(body(request("PUT", access)))
                .isEqualTo(JSON.readTree("{\"api_key\":false,\"oauth_grants\":{\"g\":true}}"));
        ok(reach);
        client.teams.setCredentialReach("u", null, Map.of("g", false));
        assertThat(body(request("PUT", access))).isEqualTo(JSON.readTree("{\"oauth_grants\":{\"g\":false}}"));
        ok("{\"id\":\"t\",\"member_ids\":[]}");
        assertThat(client.teams.removeMember("t", "u").memberIds()).isEmpty();
        request("DELETE", members + "/u");
    }

    @Test
    void teamUploadUsesMultipartAndListIncludesTeam() throws Exception {
        ok("{\"id\":\"d\",\"team_id\":\"legal\"}");
        var uploaded = client.documents.upload(new byte[]{1}, "file.pdf", "legal", null);
        assertThat(uploaded.getTeamId()).isEqualTo("legal");
        var upload = request("POST", "/accounts/acc/documents");
        assertThat(upload.getBody().readUtf8()).contains("name=\"file\"; filename=\"file.pdf\"",
                "name=\"team_id\"\r\n\r\nlegal\r\n");
        ok("[{\"id\":\"d\",\"team_id\":\"legal\"}]");
        assertThat(client.documents.list().getData().getFirst().getTeamId()).isEqualTo("legal");
        request("GET", "/accounts/acc/documents");
    }

    @Test
    void languageUsesSignerCodeAloneAndReturnsTheCanonicalValue() throws Exception {
        var localized = AssinafyClient.fromConfig(Map.of("api_key", "key", "accept_language", "en-US",
                "base_url", server.url("/v1").toString()));
        ok("{\"language\":\"en\"}");
        assertThat(localized.signerSelf.setLanguage("abc", "en-US")).isEqualTo("en");
        var sent = request("PUT", "/signers/language?signer-access-code=abc");
        assertThat(sent.getHeader("X-Api-Key")).isNull();
        assertThat(sent.getHeader("Authorization")).isNull();
        assertThat(sent.getHeader("Accept-Language")).isEqualTo("en-US");
        assertThat(body(sent)).isEqualTo(JSON.readTree("{\"language\":\"en-US\"}"));
        ok("{\"language\":\"pt-BR\"}");
        assertThat(client.users.getSelf().getLanguage()).isEqualTo("pt-BR");
        assertThat(request("GET", "/users/self").getHeader("Accept-Language")).isNull();
        ok("{\"language\":\"en\"}");
        assertThat(client.signerSelf.getSelf("abc").getLanguage()).isEqualTo("en");
        assertThatThrownBy(() -> client.signerSelf.setLanguage(" ", "en")).isInstanceOf(ValidationException.class);
        assertThatThrownBy(() -> AssinafyClient.fromConfig(Map.of("acceptLanguage", "en\ninvalid")))
                .isInstanceOf(ValidationException.class);
    }

    @Test
    void certificateExclusivityIsPerEnvelopeDocument() throws Exception {
        var certificate = SignerRef.of("signer").setVerificationMethod("DigitalCertificate");
        var payload = envelope().setSigners(List.of(certificate, SignerRef.of("other")));
        assertThatThrownBy(() -> client.envelopes.create(payload)).isInstanceOf(ValidationException.class);
        payload.setDocuments(List.of(document().setSignerIds(List.of("signer", "other"))));
        assertThatThrownBy(() -> client.envelopes.estimateCost(payload)).isInstanceOf(ValidationException.class);
        payload.setDocuments(List.of(document(), document().setId("second").setSignerIds(List.of("other"))));
        ok("{\"id\":\"env\"}");
        assertThat(client.envelopes.create(payload).id()).isEqualTo("env");
        request("POST", "/accounts/acc/envelopes");
        assertThatThrownBy(() -> client.envelopes.addDocument("env", document().setMethod("collect")))
                .isInstanceOf(ValidationException.class);
        assertThatThrownBy(() -> client.envelopes.addDocument("env", document().setSignerIds(List.of("s", "s"))))
                .isInstanceOf(ValidationException.class);
        assertThatThrownBy(() -> client.envelopes.addDocument("env",
                document().setMaxTotalCredits(BigDecimal.TEN.negate())))
                .isInstanceOf(ValidationException.class);
        assertThat(server.getRequestCount()).isOne();
    }

    @Test
    void rejectsInvalidFilingAndSignerCombinationsBeforeSending() {
        assertThatThrownBy(() -> client.teams.create("x".repeat(65), null))
                .isInstanceOf(ValidationException.class);
        assertThatThrownBy(() -> client.teams.update("t", null, "invalid"))
                .isInstanceOf(ValidationException.class);
        assertThatThrownBy(() -> client.teams.delete("../other", null)).isInstanceOf(ValidationException.class);
        assertThatThrownBy(() -> client.teams.move("t", "")).isInstanceOf(ValidationException.class);
        assertThatThrownBy(() -> client.teams.addMembers("t", List.of())).isInstanceOf(ValidationException.class);
        assertThatThrownBy(() -> client.teams.setCredentialReach("u", null, Map.of()))
                .isInstanceOf(ValidationException.class);
        var channels = SignerRef.of("s").setNotificationMethods(List.of("Email", "Whatsapp"));
        assertThatThrownBy(() -> client.assignments.estimateCost("d",
                new CreateAssignmentPayload().setSigners(List.of(channels))))
                .isInstanceOf(ValidationException.class);
        assertThatThrownBy(() -> client.documents.createFromTemplate("t", List.of(new TemplateSigner("r", "s")
                .setVerificationMethod("Whatsapp").setNotificationMethods(List.of("Email")))))
                .isInstanceOf(ValidationException.class);
        for (String method : List.of("DigitalCertificate", "IdDocumentFaceMatchBasic")) {
            var signer = SignerRef.of("signer").setEmbedded(true).setVerificationMethod(method);
            assertThatThrownBy(() -> client.envelopes.create(envelope().setSigners(List.of(signer))))
                    .isInstanceOf(ValidationException.class);
        }
        assertThatThrownBy(() -> client.envelopes.create(envelope().setMaxTotalCredits(new BigDecimal("-0.01"))))
                .isInstanceOf(ValidationException.class);
        assertThat(server.getRequestCount()).isZero();
    }

    @Test
    void retentionPeriodIncludesExplicitNullAndRejectsInvalidPeriods() throws Exception {
        String path = "/accounts/acc/document-retention";
        ok("{\"period\":null}");
        assertThat(client.accounts.getDocumentRetention().period()).isNull();
        request("GET", path);

        for (String period : List.of("P3M", "P6M", "P12M", "P24M", "P60M")) {
            var expected = JSON.createObjectNode().put("period", period);
            ok(expected.toString());
            assertThat(client.accounts.setDocumentRetention(period, "other").period()).isEqualTo(period);
            assertThat(body(request("PUT", "/accounts/other/document-retention"))).isEqualTo(expected);
        }

        ok("{\"period\":null}");
        assertThat(client.accounts.setDocumentRetention(null).period()).isNull();
        assertThat(body(request("PUT", path))).isEqualTo(JSON.readTree("{\"period\":null}"));
        assertThatThrownBy(() -> client.accounts.setDocumentRetention("P1Y"))
                .isInstanceOf(ValidationException.class);
        assertThatThrownBy(() -> client.accounts.getDocumentRetention(".."))
                .isInstanceOf(ValidationException.class);
    }

    @Test
    void retentionReadsAnnouncementKeepsAndRestoresOnlyValidIds() throws Exception {
        ok("{\"deletes_on\":\"2027-01-08\",\"kept\":false}");
        var pending = client.documents.getRetention("doc");
        assertThat(pending.deletesOn()).isEqualTo("2027-01-08");
        assertThat(pending.kept()).isFalse();
        request("GET", "/documents/doc/retention");

        ok("{\"deletes_on\":null,\"kept\":true}");
        var kept = client.documents.keep("doc");
        assertThat(kept.kept()).isTrue();
        assertThat(kept.deletesOn()).isNull();
        assertThat(request("PUT", "/documents/doc/retention/keep").getBodySize()).isZero();

        ok("{\"deletes_on\":null,\"kept\":true}");
        assertThat(client.accounts.restoreHiddenDocument("doc")).isEqualTo(kept);
        assertThat(request("PUT", "/accounts/acc/document-retention/hidden/doc/restore").getBodySize()).isZero();

        ok("null");
        assertThatThrownBy(() -> client.documents.keep("../doc")).isInstanceOf(ValidationException.class);
        assertThatThrownBy(() -> client.accounts.restoreHiddenDocument("a/b"))
                .isInstanceOf(ValidationException.class);
        assertThat(client.accounts.listHiddenDocuments().getData()).isEmpty();
        request("GET", "/accounts/acc/document-retention/hidden");
    }

    @Test
    void hiddenDocumentsPreserveDatesPaginationAndErasureRefusal() throws Exception {
        server.enqueue(new MockResponse().setHeader("X-Pagination-Current-Page", 2).setBody("""
                {"status":200,"data":[{"id":"doc","name":null,"hidden_on":"2027-01-08","erases_on":"2027-02-07"}]}
                """));
        var page = client.accounts.listHiddenDocuments(Map.of("page", "2"), "other");
        request("GET", "/accounts/other/document-retention/hidden?page=2");
        assertThat(page.getMeta().getCurrentPage()).isEqualTo(2);
        var doc = page.getData().getFirst();
        assertThat(doc.id()).isEqualTo("doc");
        assertThat(doc.name()).isNull();
        assertThat(doc.hiddenOn()).isEqualTo("2027-01-08");
        assertThat(doc.erasesOn()).isEqualTo("2027-02-07");

        server.enqueue(new MockResponse().setResponseCode(410).setBody("{\"status\":410}"));
        assertThatThrownBy(() -> client.accounts.restoreHiddenDocument(doc.id(), "other"))
                .isInstanceOfSatisfying(ApiException.class,
                        error -> assertThat(error.getStatusCode()).isEqualTo(410));
        request("PUT", "/accounts/other/document-retention/hidden/doc/restore");
    }

    @Test
    void searchDistinguishesMissingCertificationFlagAndVerificationReadsErasure() throws Exception {
        ok("[{\"awaiting_certification\":true},{\"awaiting_certification\":false},{}]");
        var page = client.documents.search(Map.of("expand", "awaiting_certification"));
        request("GET", "/accounts/acc/documents/search?expand=awaiting_certification");
        assertThat(page.getData()).extracting(item -> item.getAwaitingCertification())
                .containsExactly(true, false, null);

        ok("{\"is_valid\":true,\"erased_at\":\"2027-02-07T00:00:00Z\"}");
        var result = client.documents.verify("hash");
        assertThat(result.getIsValid()).isTrue();
        assertThat(result.getErasedAt()).isEqualTo("2027-02-07T00:00:00Z");
        request("GET", "/documents/hash/verify");
    }

    @Test
    void createRoutesSendTheIdempotencyKeyOnlyWhenSupplied(@TempDir Path directory) throws Exception {
        ok("{\"id\":\"doc\"}");
        client.documents.upload("%PDF".getBytes(), "a.pdf", "team", "key-1", "other");
        RecordedRequest upload = request("POST", "/accounts/other/documents");
        assertThat(upload.getHeader("Idempotency-Key")).isEqualTo("key-1");
        assertThat(upload.getBody().readUtf8()).contains("name=\"file\"; filename=\"a.pdf\"", "%PDF",
                "name=\"team_id\"", "\r\n\r\nteam\r\n");

        var file = Files.write(directory.resolve("b.pdf"), "%PDF-file".getBytes()).toFile();
        ok("{\"id\":\"doc\"}");
        client.documents.upload(file, null, "key-file", "other");
        upload = request("POST", "/accounts/other/documents");
        assertThat(upload.getHeader("Idempotency-Key")).isEqualTo("key-file");
        assertThat(upload.getBody().readUtf8()).contains("filename=\"b.pdf\"", "%PDF-file").doesNotContain("team_id");
        ok("{\"id\":\"doc\"}");
        client.documents.upload(file, "team", "other");
        assertThat(request("POST", "/accounts/other/documents").getHeader("Idempotency-Key")).isNull();

        ok("{\"id\":\"signer\"}");
        client.signers.create(new CreateSignerPayload("Ana", "ana@example.com"), "key-2", "other");
        assertKey(request("POST", "/accounts/other/signers"), "key-2",
                "{\"full_name\":\"Ana\",\"email\":\"ana@example.com\"}");

        ok("{\"id\":\"field\"}");
        client.fields.create(new CreateFieldPayload("text", "Role"), "key-3", "other");
        assertKey(request("POST", "/accounts/other/fields"), "key-3", "{\"type\":\"text\",\"name\":\"Role\"}");

        ok("{\"id\":\"tag\"}");
        client.tags.create(new CreateTagPayload("Legal"), Map.of("expand", "in_use"), "key-4", "other");
        assertKey(request("POST", "/accounts/other/tags?expand=in_use"), "key-4", "{\"name\":\"Legal\"}");

        ok("{\"id\":\"team\"}");
        client.teams.create("Legal", "team", "key-5", "other");
        assertKey(request("POST", "/accounts/other/teams"), "key-5",
                "{\"name\":\"Legal\",\"visibility\":\"team\"}");

        ok("{\"id\":\"account\"}");
        client.accounts.create(new AccountPayload("Branch"), "key-6");
        assertKey(request("POST", "/accounts"), "key-6", "{\"name\":\"Branch\"}");

        ok("{\"id\":\"team\"}");
        client.teams.create("Legal", null);
        assertThat(request("POST", "/accounts/acc/teams").getHeader("Idempotency-Key")).isNull();
        ok("{\"id\":\"signer\"}");
        client.signers.create(new CreateSignerPayload("Ana"), "other");
        assertThat(request("POST", "/accounts/other/signers").getHeader("Idempotency-Key")).isNull();
        ok("{\"id\":\"field\"}");
        client.fields.create(new CreateFieldPayload("text", "Role"), "other");
        assertThat(request("POST", "/accounts/other/fields").getHeader("Idempotency-Key")).isNull();
    }

    private void assertKey(RecordedRequest sent, String key, String expected) throws IOException {
        assertThat(sent.getHeader("Idempotency-Key")).isEqualTo(key);
        assertThat(body(sent)).isEqualTo(JSON.readTree(expected));
    }

    @Test
    void accountColorsAreSentClearedOrOmitted() throws Exception {
        ok("{\"id\":\"acc\",\"primary_color\":\"0055ff\"}");
        client.accounts.update(new AccountPayload().setPrimaryColor("0055ff").setSecondaryColor(null));
        assertThat(body(request("PUT", "/accounts/acc")))
                .isEqualTo(JSON.readTree("{\"primary_color\":\"0055ff\",\"secondary_color\":null}"));

        ok("{\"id\":\"acc\"}");
        client.accounts.update(new AccountPayload("Acme"));
        assertThat(body(request("PUT", "/accounts/acc"))).isEqualTo(JSON.readTree("{\"name\":\"Acme\"}"));

        ok("{\"id\":\"acc\"}");
        client.accounts.update(new AccountPayload().setPrimaryColor(null));
        assertThat(body(request("PUT", "/accounts/acc"))).isEqualTo(JSON.readTree("{\"primary_color\":null}"));
    }

    @Test
    void hiddenSignerSettingsReachEverySendAndEstimateRoute() throws Exception {
        var payload = new CreateAssignmentPayload().setSignerIds(List.of("signer"))
                .setHideSigners(true).setHideSignerCount(true);
        ok("{\"id\":\"assignment\",\"hide_signers\":true,\"hide_signer_count\":true}");
        var assignment = client.assignments.create("doc", payload);
        assertThat(assignment.getHideSigners()).isTrue();
        assertThat(assignment.getHideSignerCount()).isTrue();
        assertHidden(request("POST", "/documents/doc/assignments"));
        ok("{}");
        client.assignments.estimateCost("doc", payload);
        assertHidden(request("POST", "/documents/doc/assignments/estimate-cost"));
        ok("{}");
        client.assignments.schedule("doc", payload, "2030-01-01T12:00:00Z");
        assertHidden(request("POST", "/documents/doc/scheduled-sends"));

        var envelope = envelope().setHideSigners(true).setHideSignerCount(true);
        ok("{}");
        client.envelopes.create(envelope);
        assertHidden(request("POST", "/accounts/acc/envelopes"));
        ok("{}");
        client.envelopes.estimateCost(envelope);
        assertHidden(request("POST", "/accounts/acc/envelopes/estimate-cost"));
        ok("{}");
        client.envelopes.schedule(envelope, "2030-01-01T12:00:00Z");
        assertHidden(request("POST", "/accounts/acc/scheduled-sends"));

        var options = new CreateDocumentFromTemplateOptions().setHideSigners(true).setHideSignerCount(true);
        var signers = List.of(new TemplateSigner("role", "signer"));
        ok("{}");
        client.documents.createFromTemplate("template", signers, options);
        assertHidden(request("POST", "/accounts/acc/templates/template/documents"));
        ok("{}");
        client.documents.estimateCostFromTemplate("template", signers, options, null);
        assertHidden(request("POST", "/accounts/acc/templates/template/documents/estimate-cost"));

        ok("{}");
        client.assignments.create("doc", new CreateAssignmentPayload().setSignerIds(List.of("signer")));
        JsonNode plain = body(request("POST", "/documents/doc/assignments"));
        assertThat(plain.has("hide_signers")).isFalse();
        assertThat(plain.has("hide_signer_count")).isFalse();

        payload.setHideSignerCount(false);
        envelope.setHideSignerCount(false);
        options.setHideSignerCount(false);
        ok("{\"id\":\"assignment\",\"hide_signers\":true}");
        assignment = client.assignments.create("doc", payload);
        assertThat(assignment.getHideSigners()).isTrue();
        assertThat(assignment.getHideSignerCount()).isNull();
        assertHidden(request("POST", "/documents/doc/assignments"), false);
        ok("{}");
        client.envelopes.create(envelope);
        assertHidden(request("POST", "/accounts/acc/envelopes"), false);
        ok("{}");
        client.documents.createFromTemplate("template", signers, options);
        assertHidden(request("POST", "/accounts/acc/templates/template/documents"), false);
    }

    private void assertHidden(RecordedRequest sent) throws IOException {
        assertHidden(sent, true);
    }

    private void assertHidden(RecordedRequest sent, boolean count) throws IOException {
        JsonNode body = body(sent);
        assertThat(body.get("hide_signers")).isEqualTo(JSON.readTree("true"));
        assertThat(body.get("hide_signer_count")).isEqualTo(JSON.readTree(String.valueOf(count)));
    }

    @Test
    void collectEstimateNeedsNoEntriesButCreationDoes() throws Exception {
        var payload = new CreateAssignmentPayload().setMethod("collect").setSignerStrings("signer");
        ok("{}");
        client.assignments.estimateCost("doc", payload);
        assertThat(body(request("POST", "/documents/doc/assignments/estimate-cost")))
                .isEqualTo(JSON.readTree("{\"method\":\"collect\",\"signers\":[{\"id\":\"signer\"}]}"));
        assertThatThrownBy(() -> client.assignments.create("doc", payload)).isInstanceOf(ValidationException.class);
        assertThatThrownBy(() -> client.assignments.schedule("doc", payload, "2030-01-01T12:00:00Z"))
                .isInstanceOf(ValidationException.class);
    }

    @Test
    void tagNamesAreMeasuredAfterSpacesCollapse() throws Exception {
        ok("{\"id\":\"tag\"}");
        client.tags.create(new CreateTagPayload("a".repeat(62) + "   b"));
        request("POST", "/accounts/acc/tags");
        assertThatThrownBy(() -> client.tags.create(new CreateTagPayload("a".repeat(63) + "   b")))
                .isInstanceOf(ValidationException.class);
    }

    @Test
    void collectFieldsCarryDocumentSpecificNameAndRequirement() throws Exception {
        var box = new DisplaySettings(10, 20, 100, 30, 12);
        var payload = new CreateAssignmentPayload().setMethod("collect").setCollectEntries(List.of(
                new CollectAssignmentEntry("page", List.of(
                        new CollectFieldPlacement("signer", "field", box, null, "Job title", false),
                        new CollectFieldPlacement("signer", "other", box)))));
        ok("{\"id\":\"assignment\",\"items\":[{\"id\":\"item\",\"field_name\":\"Job title\"}]}");
        var assignment = client.assignments.create("doc", payload);
        assertThat(assignment.getItems().getFirst().getFieldName()).isEqualTo("Job title");
        JsonNode fields = body(request("POST", "/documents/doc/assignments")).at("/entries/0/fields");
        assertThat(fields.get(0).get("field_name").asText()).isEqualTo("Job title");
        assertThat(fields.get(0).get("field_required").isBoolean()).isTrue();
        assertThat(fields.get(0).get("field_required").asBoolean()).isFalse();
        assertThat(fields.get(1).has("field_name")).isFalse();
        assertThat(fields.get(1).has("field_required")).isFalse();
        ok("{}");
        client.assignments.estimateCost("doc", payload.setSignerStrings("signer"));
        assertThat(body(request("POST", "/documents/doc/assignments/estimate-cost")).at("/entries/0/fields"))
                .isEqualTo(fields);
    }

    @Test
    void signerUpdateCanCancelEarlierLinks() throws Exception {
        ok("{\"id\":\"signer\"}");
        client.signers.update("signer", new UpdateSignerPayload().setEmail("new@example.com")
                .setCancelPreviousLinks(true));
        assertThat(body(request("PUT", "/accounts/acc/signers/signer")))
                .isEqualTo(JSON.readTree("{\"email\":\"new@example.com\",\"cancel_previous_links\":true}"));
        ok("{\"id\":\"signer\"}");
        client.signers.update("signer", new UpdateSignerPayload().setEmail("new@example.com"));
        assertThat(body(request("PUT", "/accounts/acc/signers/signer")))
                .isEqualTo(JSON.readTree("{\"email\":\"new@example.com\"}"));
        assertThatThrownBy(() -> client.signers.update("signer",
                new UpdateSignerPayload().setCancelPreviousLinks(true))).isInstanceOf(ValidationException.class);
    }

    @Test
    void dispatchListSendsTheSortOrder() throws Exception {
        ok("[]");
        client.webhooks.listDispatches(new ListDispatchesParams().setSort("-delivered"));
        request("GET", "/accounts/acc/webhooks?sort=-delivered");
    }
}
