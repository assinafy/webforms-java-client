# Assinafy Webforms Java Client SDK

*[Leia em português](README.md) · English*

Java 25 client for the [Assinafy API](https://api.assinafy.com.br/v1/docs). Use an API key or OAuth.
Manage login, passwords, MFA and keys in Assinafy. New integrations can also use `com.assinafy:assinafy-sdk`.

See the [API reference](docs/API_REFERENCE.md), [examples](docs/EXAMPLES.md) and [installation guide](docs/INSTALLATION.md).

## Install

The SDK requires Java 25+, Maven 3.9.16–3.x when using Maven, and TLS 1.2+.

```xml
<dependency>
    <groupId>com.assinafy</groupId>
    <artifactId>webforms-java-client-sdk</artifactId>
    <version>2.21.0</version>
</dependency>
```

```groovy
implementation 'com.assinafy:webforms-java-client-sdk:2.21.0'
```

Use [GitHub Packages](docs/INSTALLATION.md#github-packages) if this version is unavailable on Maven Central.

## Configure the client

Create one thread-safe client per credential/account and reuse it. Keep credentials in environment variables
or secret storage; the SDK does not read `.env` files.

```java
AssinafyClient client = new AssinafyClient(new AssinafyClientOptions()
    .setApiKey(System.getenv("ASSINAFY_API_KEY"))
    .setAccountId(System.getenv("ASSINAFY_ACCOUNT_ID"))
    .setAcceptLanguage("en")
    .setMaxRetries(2));
```

The API key takes precedence over a bearer token at `https://api.assinafy.com.br/v1`. Only safe reads
retry on 429/503. Mutations are sent once. Results are typed models, `PaginatedResult<T>` or `byte[]`.
`ApiException` exposes refusal codes, OAuth errors and rate limits.

## End-to-end signing flow

Upload a PDF or DOC/DOCX/ODT (converted to PDF; 25 MB/2,000 pages max), wait for metadata, then add optional terms.

```java
DocumentDetails document = client.documents.upload(new File("contract.pdf"));
document = client.documents.waitUntilReady(document.getId(), 60_000, 2_000);

DocumentContractResult terms = client.contracts.set(document.getId(), new DocumentContractInput()
    .setStatus("active").setCounterpartyName("Example Company")
    .setStartDate("2026-11-01").setEndDate("2027-10-31"));
```

Create or reuse the signer and estimate the cost. Save a unique `savedKey` per document before sending.
Reuse it only to [recover a lost response](docs/API_REFERENCE.md#assignment-create-and-estimate).

```java
Signer signer = client.signers.findOrCreate(
    new CreateSignerPayload("Example Signer", "signer@example.com"));

SignerRef recipient = SignerRef.of(signer.getId()).setVerificationMethod("Email")
    .setNotificationMethods(List.of("Email")).setStep(1);
var request = new CreateAssignmentPayload().setMethod("virtual").setSigners(List.of(recipient));
CostEstimate estimate = client.assignments.estimateCost(document.getId(), request);
if (!Boolean.TRUE.equals(estimate.getHasSufficientResources())) {
    throw new IllegalStateException(estimate.getBlockingReason());
}
Assignment assignment = client.assignments.create(document.getId(), request, savedKey);
```

On paid plans, use `setApprovers` for review before signing and `setAllowHandoff(true)` for one-time transfers.
After verification, check `signerSelf.getWorkflow` and present the action for that role.
See [approvals, handoffs and sender replacements](docs/EXAMPLES.md#approvals-handoffs-and-replacements).

| Verification | Notification | Requirements |
|---|---|---|
| `Email` | `Email` | Default, one-time code |
| `Whatsapp` | `Whatsapp` | Paid-plan notification channel |
| `IdDocumentFaceMatchBasic` | `Email` or `Whatsapp` | Feature enabled, signer CPF, explicit biometric consent |
| `DigitalCertificate` | `Email` or `Whatsapp` | Feature enabled, CPF or CNPJ, `virtual`, signer alone in its step |

DigitalCertificate supports the signer's ICP-Brasil A1/A3 certificate through the browser Web PKI flow and
produces a qualified PAdES artifact. Biometric `InReview` allows signing but holds certification until the
workspace approves or rejects the private evidence. Estimate first because plan features and credits vary.

Signer calls use only `signer-access-code`. The signer may choose `en` or `pt-BR` with
`signerSelf.setLanguage` before verification. In this virtual email flow, collect the code and explicit
consent to the terms from the signer. Submit only after the signer confirms their intent to sign.

```java
client.signerSelf.verifyEmail(codeEnteredBySigner, signerAccessCode);
client.signerSelf.confirmSignerData(document.getId(), signerAccessCode,
    new ConfirmSignerDataPayload().setEmail(signer.getEmail()).setHasAcceptedTerms(termsAccepted));
DocumentDetails signingView = client.signerSelf.getSign(signerAccessCode, null, "require_scroll_to_end", null);
boolean mustScroll = Boolean.TRUE.equals(signingView.getRequireScrollToEnd());
boolean closed = Boolean.TRUE.equals(signingView.getSignerAccessClosed());
if (!closed && termsAccepted && signerConfirmed && (!mustScroll || reachedEnd)) {
    client.assignments.signEntries(signingView.getId(), assignment.getId(), signerAccessCode, List.of(), reachedEnd);
}
```

Before sending, use `setRequireScrollToEnd(true)` to require scrolling. Set `reachedEnd` only after the signer
reaches the end. On paid plans, `setHideSigners(true)` hides signers from each other. Use `setRequireSignatureImage(true)` to require a [saved signature](docs/EXAMPLES.md#signature-images)
for virtual signing. For `collect`, upload both signature and initials and submit [field values](docs/EXAMPLES.md#field-definitions).
For biometrics, check `getIdentityVerification` and obtain consent before `startIdentityVerification`.
Wait for certification by webhook or polling. For a qualified signature, request `pades`.

```java
DocumentDetails current = client.documents.details(document.getId());
if ("certificated".equals(current.getStatus())) {
    byte[] signedPdf = client.documents.download(current.getId(), "certificated");
}
```

Pass `teamId` and the account override to `documents.upload` to restrict access. New documents inherit the
[template’s team](docs/EXAMPLES.md#teams-and-workspace-identity). Use `teams.moveTemplate` for future sends.
Search with `expand=awaiting_certification` to find signed documents awaiting certification. For
[signer searches and original files](docs/EXAMPLES.md#signer-documents), use the signer code. If `getReadable()`
is false, direct the signer to that document’s own link. Enable `setSignerEmailFailed(true)` for delivery alerts.

Owners can [configure retention](docs/EXAMPLES.md#document-retention) or exempt a document with
`client.documents.keep(id)` on eligible plans. On any plan, restore hidden documents before erasure.
Disabling retention leaves scheduled erasures in effect.

## Envelopes and embedded signing

`client.envelopes` sends up to 20 documents to up to 20 signers with one invitation per signer. Estimate first,
set `max_total_credits`, and use a stable idempotency key for recovery. Each document keeps its own certificate.
For signing inside your app, register exact HTTPS origins through `client.embed`, set `embedded=true` on the
signer, and mint a fresh five-minute, single-use iframe session. Never log its URL or exchange the token yourself.
Origin registration and session creation require an API key or user session. After signer access closes,
`requestCertifiedCopy` delivers a new link to the original signing contact.
See [complete payloads and flows](docs/EXAMPLES.md#envelopes-and-embedded-signing).

Schedule assignments/envelopes with `schedule`, then manage them through `client.scheduledSends`. Watchers, signer
capacities and delivery history are in the [payload catalog](docs/API_REFERENCE.md#scheduled-sends-watchers-and-delivery-history).

## Signed webhooks

New or changed endpoint URLs must use HTTPS; legacy stored HTTP URLs remain available for exact lookup/deletion.
Store the secret from creation (or an update enabling signing) at once: list/view responses omit it.

```java
WebhookEndpoint endpoint = client.webhooks.createEndpoint(new WebhookEndpointPayload()
    .setUrl("https://example.com/webhooks/assinafy").setEmail("ops@example.com")
    .setEvents(List.of("document_ready", "signer_signed_document")).setSigningEnabled(true));
WebhookVerifier webhookVerifier = new WebhookVerifier(endpoint.secret());
WebhookEvent event = webhookVerifier.verify(webhookId, webhookTimestamp, webhookSignature, rawBody);
```

Verify the raw body before acknowledging, deduplicate by `webhook-id`, answer 2xx quickly, and process later.
API keys/user sessions can later read the secret. OAuth apps can rotate it with `webhooks:write`;
`rotateEndpointSecret(id, true)` retains the old key for 24 hours while deliveries carry both signatures.

## OAuth 2.1 marketplace connections

For [customer workspaces](docs/EXAMPLES.md#1-start-a-connection), register exact HTTPS callbacks and use S256 PKCE.
Save state and verifier per request. Validate the callback and handle denial before exchanging the code.

```java
String verifier = OAuthResource.generateCodeVerifier();
String state = OAuthResource.generateState();
String authorizeUrl = client.oauth.authorizationUrl(new OAuthAuthorizationRequest(
    "client-id", "https://example.com/oauth/callback")
    .setScopes(List.of("documents:read", "documents:write", "offline_access"))
    .setState(state).setCodeVerifier(verifier));

if (!storedState.equals(returnedState) || !"https://auth.assinafy.com.br".equals(returnedIss)
        || returnedError != null) {
    throw new IllegalStateException("Invalid OAuth callback");
}
OAuthTokens tokens = client.oauth.exchangeAuthorizationCode(
    "client-id", clientSecret, code, "https://example.com/oauth/callback", storedVerifier);
AssinafyClient asUser = new AssinafyClient(
    new AssinafyClientOptions().setToken(tokens.getAccessToken()));
String workspaceId = asUser.accounts.list().getFirst().getId();
tokenStore.replaceAtomically(workspaceId, tokens);
```

Check the granted scopes. Serialize refreshes per workspace. Each new refresh token lasts 30 days.
After an uncertain outcome, reconnect. On disconnect, revoke the latest stored refresh token.

```java
if (disconnectRequested) {
    client.oauth.revoke("client-id", clientSecret, storedRefreshToken, "refresh_token");
} else if (refreshRequired) {
    var rotated = client.oauth.refreshToken("client-id", clientSecret, storedRefreshToken);
    tokenStore.replaceAtomically(workspaceId, rotated);
}
```

## Build and support

Run `./mvnw verify` or `docker compose run --rm test`. See the [Javadoc build](docs/INSTALLATION.md),
[Changelog](CHANGELOG.md) and [MIT license](LICENSE).
