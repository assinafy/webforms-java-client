# Examples

Worked end-to-end examples for the SDK. The [API reference](API_REFERENCE.md) contains the complete
operation matrix and centralized request/response payload definitions.

## Response envelope

Outside OAuth, the API wraps JSON responses in an envelope.

```json
{ "status": 200, "message": "", "data": { "id": "document-id" } }
```

- `status` — the logical status (normally mirrors the HTTP status). A value `>= 400` is raised as an `ApiException`,
  even when the HTTP status is 200.
- `message` — a human-readable message (populated on errors).
- `data` — the payload. The SDK unwraps `data` and returns it as the typed model; the examples below show the
  contents of `data` only. Paginated endpoints also read `X-Pagination-*` response headers into
  `PaginatedResult.getMeta()`.
- Logo, document artifact, thumbnail, page-image, and signature-image downloads are raw binary responses;
  those methods reject API errors before returning `byte[]`.

Error envelope example (raised as `ApiException`, `getStatusCode() == 401`):

```json
{ "status": 401, "data": null, "message": "Credenciais inválidas." }
```

The OAuth endpoints are the documented exception: RFC 6749, OpenID Connect, and RFC 8615 each require a flat
object, so `/oauth/token`, `/oauth/revoke`, `/oauth/userinfo`, and the protected-resource metadata answer with
the object itself. A failure there is still an `ApiException`, and `getOAuthError()` carries its `error` code.

## Client Setup

```java
import com.assinafy.sdk.AssinafyClient;
import com.assinafy.sdk.AssinafyClientOptions;

// Using API key (recommended) — sent as the X-Api-Key header
AssinafyClient client = new AssinafyClient(new AssinafyClientOptions()
    .setApiKey(System.getenv("ASSINAFY_API_KEY"))
    .setAccountId(System.getenv("ASSINAFY_ACCOUNT_ID")));

// Optional: another API environment, and retries of safe reads on HTTP 429/503 (mutations are never replayed)
AssinafyClient configured = new AssinafyClient(new AssinafyClientOptions()
    .setApiKey(System.getenv("ASSINAFY_API_KEY"))
    .setAccountId(System.getenv("ASSINAFY_ACCOUNT_ID"))
    .setBaseUrl(System.getenv("ASSINAFY_BASE_URL"))   // null keeps the production default
    .setMaxRetries(2));

// Factory methods
AssinafyClient c1 = AssinafyClient.create("api-key", "account-id");
AssinafyClient c2 = AssinafyClient.create("api-key", "account-id", opts -> opts.setTimeoutMs(60_000));
AssinafyClient c3 = AssinafyClient.fromConfig(Map.of(
    "api_key", "k_xxx",
    "account_id", "acc_xxx"
));
```

## Teams and workspace identity

Use the owner client for administrative calls. The JSON examples show unwrapped `data`. Each example
assumes the named workspace, member, documents and OAuth grant belong to the caller's integration.

```java
List<Team> teams = client.teams.list();
Team legal = client.teams.create("Legal", "sender");
String teamId = legal.id();
Team renamed = client.teams.update(teamId, "Legal review", null);
Team.Membership added = client.teams.addMembers(teamId, List.of(userId));
TeamCredentialReach reach = client.teams.getCredentialReach(userId);
TeamCredentialReach narrowed = client.teams.setCredentialReach(userId, null, Map.of(grantId, false));
```

Creation sends `{"name":"Legal","visibility":"sender"}`. The update sends `{"name":"Legal review"}`.
Both return a team. List returns an array of teams. Adding members sends `{"user_ids":["member"]}` and
returns the team and access settings below. OAuth callers receive an empty `credentials` array.

```json
{
  "team": {
    "id": "legal", "name": "Legal review", "visibility": "sender", "member_ids": ["member"],
    "created_at": "2026-12-01T10:00:00Z", "updated_at": "2026-12-01T10:05:00Z"
  },
  "credentials": [{
    "user_id": "member", "api_key": false,
    "oauth_grants": [{"id": "grant", "client": "Example", "workspace_wide": true}]
  }]
}
```

The two reach operations require owner API key or user-session authentication. GET has no body. PUT
sends `{"oauth_grants":{"grant":false}}` in this example. Add `"api_key":false` to narrow that key too.
Both return the access object without `user_id`. Here is the response after narrowing the grant.

```json
{"api_key":false,"oauth_grants":[{"id":"grant","client":"Example","workspace_wide":false}]}
```

### Filing documents

Choose a team at creation to control visibility from the first request. Pass null as the final account
argument to use the configured workspace. Outside a team, everyone in the workspace can see the document.

```java
DocumentDetails upload = client.documents.upload(new File("contract.pdf"), teamId, null);
DocumentDetails generated = client.documents.createFromTemplate(templateId,
    List.of(new TemplateSigner(roleId, signerId)), new CreateDocumentFromTemplateOptions().setTeamId(teamId));
DocumentDetails filed = client.teams.moveDocument(documentId, teamId);
DocumentEnvelope grouped = client.teams.moveEnvelope(envelopeId, teamId);
TemplateDetails movedTemplate = client.teams.moveTemplate(templateId, teamId);
```

Multipart upload takes `file` and `team_id`. Template generation sends
`{"signers":[{"role_id":"role","id":"signer"}],"team_id":"legal"}`. Each move sends `{"team_id":"legal"}`.
The [document](API_REFERENCE.md#response-payload-catalog) and
[envelope](API_REFERENCE.md#complete-request-and-response-fields) responses include `team_id`.
`PUT /accounts/{accountId}/templates/{templateId}/team` returns the updated template. For example,
the following response has no page or role expansion.

```json
{
  "resource":"template", "id":"template-id", "team_id":"legal", "name":"Agreement",
  "document_name":"Agreement.pdf", "message":null, "status":"Ready",
  "pages":[], "roles":[], "tags":[], "default_document_tags":[],
  "created_at":"2026-12-01T10:00:00Z", "updated_at":"2026-12-17T10:00:00Z"
}
```

Read `getTeamId()` on list items and details. Future documents inherit the template's team, so omit
`setTeamId` or name that same team. Documents already generated retain their existing visibility.
For an owner, moving to null sends `{"team_id":null}` and restores workspace visibility.

```java
Team.MoveResult moved = client.teams.move(teamId, destinationTeamId);
Team remaining = client.teams.removeMember(teamId, userId);
boolean deleted = client.teams.delete(teamId, null);
```

Bulk move sends `{"team_id":"archive"}` and returns counts such as `{"documents":3,"envelopes":1,"templates":2}`.
Removing a member takes no body and returns the team with updated `member_ids`. Deletion takes no body
and returns `{"deleted":true}`. Pass null to protect nonempty teams, another team ID to transfer contents,
or `""` to send `?team_id=` and release everything to the workspace.

### Identity and message language

```java
AccountIdentity current = client.accounts.getIdentity();
var address = new AccountIdentity.Address("Example Street", null, "10", "Centre", null, null, postalCode);
var identity = new AccountIdentity(null, taxpayerId, "Example", phone, "billing@example.com",
    null, null, null, address, null, null);
AccountIdentity saved = client.accounts.updateIdentity(identity);
String language = client.signerSelf.setLanguage(signerAccessCode, "en-US");
```

For the first identity save, supply real values from the workspace owner. The request omits null fields.

```json
{
  "name":"Example","taxpayer_id":"<CPF or CNPJ>","phone_number":"<contact>","email":"billing@example.com",
  "address":{"line1":"Example Street","house_number":"10","neighborhood":"Centre","postal_code":"<postal code>"}
}
```

GET and PUT return the same shape. Later requests can send a subset of editable fields.

```json
{
  "id":"identity","name":"Example","taxpayer_id":"<CPF or CNPJ>","phone_number":"<contact>",
  "email":"billing@example.com","municipal_inscription":null,"state_inscription":null,"company":null,
  "address":{"line1":"Example Street","line2":null,"house_number":"10","neighborhood":"Centre",
             "city":null,"state":null,"postal_code":"<postal code>"},
  "created_at":"2026-12-01T10:00:00Z","updated_at":"2026-12-01T10:00:00Z"
}
```

Language selection uses only the signer access code. `{"language":"en-US"}` returns `{"language":"en"}`.
The preference also applies to future invitations in this workspace. Use `setAcceptLanguage("en")` on the
client options to request English API messages independently of the signer's preference.

## Accounts and authenticated user

```java
List<WorkspaceAccount> accounts = client.accounts.list();                       // GET /accounts
WorkspaceAccount account = client.accounts.get();                              // GET /accounts/{defaultId}
WorkspaceAccount created = client.accounts.create(                             // POST /accounts
    new AccountPayload("Legal Operations").setNotificationSenderType("Account"));
WorkspaceAccount renamed = client.accounts.update(                             // PUT /accounts/{defaultId}
    new AccountPayload().setName("Legal").setPrimaryColor("0055ff").setSecondaryColor(null)); // null clears

AccountTheme theme = client.accounts.getTheme();                               // GET .../theme
AccountLogo stored = client.accounts.uploadLogoWithMetadata(pngBytes, "logo.png");
byte[] logo = client.accounts.downloadLogo();                                  // GET .../logo
client.accounts.deleteLogo();                                                  // DELETE .../logo

List<DocumentStatsRow> monthly = client.accounts.stats(Map.of("granularity", "monthly"));
List<DocumentStatsRow> daily = client.accounts.stats(
    Map.of("granularity", "daily", "month", "2026-08"));

User me = client.users.getSelf();                                              // GET /users/self
List<WorkspaceAccount> workspaces = me.getAccounts();                          // data.accounts
NotificationPreferences current = client.users.getNotificationPreferences();
NotificationPreferences updated = client.users.updateNotificationPreferences(
    new NotificationPreferences().setDocumentCompleted(true).setSignerDeclined(true)
        .setSignerEmailFailed(true).setPlanLimitNear(true).setPlanLimitReached(true));
List<DocumentStatsRow> crossAccount = client.users.stats(Map.of("granularity", "monthly"));

// Permanent. The explicit ID avoids deleting the client's default workspace by mistake.
client.accounts.delete(false, created.getId());
```

Upload a logo once with `POST /accounts/{accountId}/logo`, using multipart field `file`.
`uploadLogoWithMetadata` returns the following data. Use `uploadLogo` when you do not need the result.

```json
{"mime_type":"image/png","version":1797361154,"updated_at":"2026-12-15T18:59:14Z"}
```

The update sends `{"name":"Legal","primary_color":"0055ff","secondary_color":null}`. Uncalled color setters
leave the stored colors unchanged.

Account creation requires `name`. Both creation and update accept `primary_color`, `secondary_color` and
`notification_sender_type` (`User` or `Account`). To require MFA for members in Assinafy apps, the owner first enables MFA on their own login.

```java
WorkspaceAccount workspace = client.accounts.update(new AccountPayload().setRequireMfa(true));
Boolean policy = workspace.getRequireMfa();
```

The PUT sends `{"require_mfa":true}` and returns the full
[workspace account](API_REFERENCE.md#response-payload-catalog) with `require_mfa: true`. False disables
the policy. Omit the setter for unrelated updates.

Account and user stats return `DocumentStatsRow[]`; each row contains `period`, `documents_uploaded`, `documents_sent`,
`signature_requests`, `signature_requests_notification_email`,
`signature_requests_notification_whatsapp`, optional `signature_requests_notification_bypass`,
`signature_requests_verification_email`, `signature_requests_verification_whatsapp`,
optional `signature_requests_verification_bypass`, `signature_requests_verification_digital_certificate`,
`signature_requests_viewed`, `signature_requests_completed`, and `documents_certified`. Daily stats require a
`month` in `YYYY-MM` form.

The example sends this partial `PUT /users/self/notification-preferences` body and reads
[all 16 email switches](API_REFERENCE.md#notification-preferences) from `data`. Omitted keys keep their values.

```json
{
  "DocumentCompleted": true,
  "SignerDeclined": true,
  "SignerEmailFailed": true,
  "PlanLimitNear": true,
  "PlanLimitReached": true
}
```

Use `updated.getSignerEmailFailed()` for email delivery failure alerts. The corresponding workspace policy
key is `SignerEmailFailed`. Use `documents.notificationHistory(documentId)` for individual delivery outcomes.
`PlanLimitNear` and `PlanLimitReached` control monthly usage notices for Free workspace owners.

## Document retention

An owner can inspect [the retention rules](API_REFERENCE.md#document-retention) before choosing a period.
The workspace setting affects documents already finished. Use an owner API key or session.

```java
DocumentRetentionSetting policy = client.accounts.getDocumentRetention();
DocumentRetention state = client.documents.getRetention(documentId);
PaginatedResult<HiddenDocument> hidden = client.accounts.listHiddenDocuments(
    Map.of("page", "1", "per-page", "20"));
```

The three reads take no body. Example `data` values in order follow.

```json
{"period":"P12M"}
```
```json
{"deletes_on":"2027-01-08","kept":false}
```
```json
[{"id":"doc1","name":"Agreement.pdf","hidden_on":"2027-01-08","erases_on":"2027-02-07"}]
```

After an owner chooses a policy, send just that choice. For example, `setDocumentRetention("P12M")`
sends and returns `{"period":"P12M"}`. To stop future hiding, `setDocumentRetention(null)` sends and
returns `{"period":null}`. This leaves erasure dates on already hidden documents in effect.

```java
DocumentRetentionSetting saved = client.accounts.setDocumentRetention(ownerSelectedPeriod);
```

To permanently exempt a visible document or restore a selected hidden one, use the corresponding empty-body
PUT. Both successful actions return `{"deletes_on":null,"kept":true}` for the exempted document.

```java
DocumentRetention kept = client.documents.keep(visibleDocumentId);
DocumentRetention restored = client.accounts.restoreHiddenDocument(hiddenDocumentId);
```

After erasure, `client.documents.verify(hash).getErasedAt()` returns the ISO 8601 timestamp. A valid
hash can outlive the file. Do not retry a download that returns 410 for erasure.

## OAuth — acting in someone else's workspace

An API key automates *your own* workspace. OAuth is for an application that other Assinafy customers connect
to *their* workspace: they approve it once, and you receive tokens limited to the permissions they granted and
to the single workspace they chose. Nothing below applies to an API-key integration.

Register the application in the Assinafy app under **Settings → OAuth applications**; you receive a
`client_id`, and a `client_secret` for a confidential (server-side) application. PKCE is mandatory for every
application, confidential ones included.

### 1. Start a connection

```java
// Fresh per connection attempt. Keep both in the user's session — steps 2 and 3 need them.
String verifier = OAuthResource.generateCodeVerifier();
String state = OAuthResource.generateState();

String authorizeUrl = client.oauth.authorizationUrl(
    new OAuthAuthorizationRequest("your-client-id", "https://myapp.example/oauth/callback")
        .setScopes(List.of("documents:read", "documents:write", "offline_access"))
        .setState(state)
        .setCodeVerifier(verifier));
// Send the browser there with a full page navigation, not an AJAX call.
```

Produces, with every value URL-encoded:

```
https://auth.assinafy.com.br/oauth/authorize
  ?response_type=code
  &client_id=your-client-id
  &redirect_uri=https://myapp.example/oauth/callback
  &scope=documents:read documents:write offline_access
  &state=<state>
  &code_challenge=<base64url(sha256(verifier))>
  &code_challenge_method=S256
  &resource=https://api.assinafy.com.br
```

### 2. Handle the return and exchange the code

```java
// On https://myapp.example/oauth/callback?code=...&state=...&iss=https://auth.assinafy.com.br
// (or ?error=access_denied&error_description=...&state=...&iss=... — check state and iss first there too)
if (!storedState.equals(returnedState) || !"https://auth.assinafy.com.br".equals(returnedIss)) {
    throw new IllegalStateException("Authorization response is not ours");
}
if (returnedError != null) {
    // access_denied, invalid_scope, invalid_request, unsupported_response_type or invalid_target: no code.
    throw new IllegalStateException("Connection not approved: " + returnedError);
}

OAuthTokens tokens = client.oauth.exchangeAuthorizationCode(
    "your-client-id", "your-client-secret",   // pass null as the secret for a public application
    code, "https://myapp.example/oauth/callback", storedVerifier);
```

Request `POST /oauth/token` (`Content-Type: application/x-www-form-urlencoded`; shown unencoded, one field per
line):

```
grant_type=authorization_code
&code=<one-time code, valid 60 seconds>
&redirect_uri=https://myapp.example/oauth/callback
&code_verifier=<the stored verifier>
&client_id=your-client-id
&client_secret=your-client-secret
&resource=https://api.assinafy.com.br
```

Response — a flat object, not the `{status,message,data}` envelope:

```json
{
  "access_token": "eyJhbGciOiJSUzI1...",
  "token_type": "Bearer",
  "expires_in": 3600,
  "refresh_token": "def502...",
  "scope": "documents:read documents:write",
  "id_token": null
}
```

`scope` is what you actually received; read it instead of assuming. `refresh_token` is present only when
`offline_access` was requested and consented, and `id_token` only when `openid` was granted.
`issued_token_type` is optional and belongs to the platform’s RFC 8693 token-exchange response;
`OAuthTokens.getIssuedTokenType()` preserves it when supplied. The SDK exposes authorization-code
and refresh grants for app integrations.

### 3. Call the API as the user

```java
AssinafyClient asUser = new AssinafyClient(
    new AssinafyClientOptions().setToken(tokens.getAccessToken()));

// A token belongs to exactly one workspace, and the workspace list returns that one.
String workspaceId = asUser.accounts.list().getFirst().getId();
store.replaceAtomically(workspaceId, tokens);

PaginatedResult<DocumentListItem> documents = asUser.documents.list(Map.of(), workspaceId);
```

Calling a different workspace — even another one the same user belongs to — answers 403. Connect each
workspace separately and keep tokens per workspace.

### 4. Refresh, and handle a missing scope

Request — `POST /oauth/token`, `application/x-www-form-urlencoded`:

```text
grant_type=refresh_token
&refresh_token=<most recently stored refresh token>
&client_id=your-client-id
&client_secret=your-client-secret
```

Public apps omit `client_secret`. The response has the same token fields as the authorization-code
response above, including a new `refresh_token`. Save both tokens atomically before using the access token.
A blank or missing access token or a missing, blank or unchanged refresh token raises `ValidationException`.
Access tokens last one hour. Serialize the read, refresh and save per connection. Reusing a retired
refresh token ends the connection. If a timeout, dropped connection or server failure leaves the outcome
uncertain, reload storage and continue only with a newer token. Otherwise reconnect.

```java
String storedRefreshToken = store.load(workspaceId).getRefreshToken();
OAuthTokens renewed = client.oauth.refreshToken("your-client-id", "your-client-secret", storedRefreshToken);
store.replaceAtomically(workspaceId, renewed);

asUser = new AssinafyClient(new AssinafyClientOptions()
    .setToken(renewed.getAccessToken())
    .setAccountId(workspaceId));

try {
    asUser.documents.upload(new File("contract.pdf"));
} catch (ApiException e) {
    if (!"insufficient_scope".equals(e.getOAuthError()) && !"InsufficientScope".equals(e.getCode())) {
        throw e;
    }
    String missing = e.getRequiredScope();
    redirectToAuthorize(missing == null ? "documents:write" : missing);
}
```

For this upload, `documents:write` is the required permission when the server omits the challenge.
For other calls, use the [scope table](API_REFERENCE.md#oauth-21-authorization-code-flow). Confirm that
the application is allowed to request the scope, then start a new authorization with the additional scope.

### 5. Identify the user, and disconnect

```java
// Needs the openid scope; name needs profile and email needs email.
OAuthUserInfo who = asUser.oauth.userInfo();        // GET /oauth/userinfo
String subject = who.getSub();

// When the user disconnects in your product, revoke rather than only forgetting the token, and revoke the
// refresh token saved most recently: every refresh retired the one before it. Every token outcome answers 200 —
// a retired token too, while the connection stays active — so this never reveals whether a token existed.
client.oauth.revoke("your-client-id", "your-client-secret",
    store.load(workspaceId).getRefreshToken(), "refresh_token");
```

`GET /oauth/userinfo` has no request body and uses the OAuth bearer token. Its flat response
contains these claims; `name` requires `profile`, and `email`/`email_verified` require `email`:

```json
{
  "sub": "user-id",
  "name": "Example User",
  "email": "user@example.com",
  "email_verified": true
}
```

`POST /oauth/revoke` uses a form body:

```text
token=<most recently stored refresh token>
&token_type_hint=refresh_token
&client_id=your-client-id
&client_secret=your-client-secret
```

`token_type_hint` and `client_secret` are optional. Success is HTTP 200 with no response payload
required by the SDK. Revoking an unknown or retired token also returns HTTP 200.

Discovery, if you configure endpoints dynamically:

```java
OAuthProtectedResource metadata = client.oauth.protectedResourceMetadata();
// GET https://api.assinafy.com.br/.well-known/oauth-protected-resource
metadata.getResource();              // "https://api.assinafy.com.br"
metadata.getAuthorizationServers();  // ["https://auth.assinafy.com.br"]
metadata.getScopesSupported();
```

The metadata request has no body and requires no credentials. Its complete flat response is:

```json
{
  "resource": "https://api.assinafy.com.br",
  "authorization_servers": ["https://auth.assinafy.com.br"],
  "scopes_supported": [
    "documents:read", "documents:write", "templates:read", "templates:write",
    "account:read", "webhooks:write", "teams:read", "teams:write", "openid", "profile", "email"
  ],
  "bearer_methods_supported": ["header"]
}
```

Most OAuth libraries need only the issuer, `https://auth.assinafy.com.br`, and read the authorize, token,
revoke, userinfo, and JWKS URLs from its own
`/.well-known/oauth-authorization-server` document. That document is served by the authorization server, not
by this API.

## Documents

### Upload — `POST /accounts/{account_id}/documents`

```java
DocumentDetails doc = client.documents.upload(new File("contract.pdf"));
DocumentDetails doc2 = client.documents.upload(pdfBytes, "contract.pdf");
DocumentDetails doc3 = client.documents.upload(new File("terms.docx")); // .doc, .docx and .odt become PDF
DocumentDetails doc4 = client.documents.upload(new File("contract.pdf"), null, savedKey, null); // recoverable
```

Request: `multipart/form-data` with a single `file` part (a PDF, or a `.doc`, `.docx` or `.odt` file the API
converts to PDF; max 25 MB and 2,000 pages). The converted document keeps the name with a `.pdf` extension.
The last call sends `Idempotency-Key`. Save a new key per upload and repeat it only after a lost response: the
API then returns that document as it is now. An OAuth token needs `documents:read` as well, or the key is
ignored and a repeat creates another document. Accounts, signers, fields, tags and teams
[accept keys too](API_REFERENCE.md#idempotent-creation).
Response `data`:

```json
{
  "resource": "document",
  "id": "1031ff796b7215922eac00acdcca",
  "account_id": "account-id",
  "template_id": null,
  "name": "contract.pdf",
  "status": "uploaded",
  "artifacts": { "original": "https://api.assinafy.com.br/v1/documents/document-id/download/original" },
  "is_closed": false,
  "signing_url": "https://app.example.com/sign/example",
  "decline_reason": null,
  "declined_by": null,
  "tags": [],
  "created_at": "2026-06-05T20:49:18Z",
  "updated_at": "2026-06-05T20:49:19Z",
  "pages": []
}
```

### Get details — `GET /documents/{document_id}`

```java
DocumentDetails details = client.documents.details(doc.getId());      // alias: client.documents.get(id)
DocumentDetails ready   = client.documents.waitUntilReady(doc.getId(), 60_000, 2_000);
```

Response `data` (once processed — note the populated `pages`; `assignment` stays null until you send):

```json
{
  "resource": "document",
  "id": "1031ff796b7215922eac00acdcca",
  "name": "contract.pdf",
  "status": "metadata_ready",
  "artifacts": {
    "original": "https://.../download/original",
    "thumbnail": "https://.../thumbnail"
  },
  "is_closed": false,
  "assignment": null,
  "pages": [
    { "id": "1031ff79aca3e44a04b2575ae900", "number": 1, "height": 1651, "width": 1275,
      "download_url": "https://.../pages/1031ff79aca3e44a04b2575ae900/download" }
  ]
}
```

### List — `GET /accounts/{account_id}/documents`

```java
PaginatedResult<DocumentListItem> page = client.documents.list(
    Map.of("page", "1", "per_page", "20", "sort", "updated_at"));
System.out.println("Total: " + page.getMeta().getTotal());   // from X-Pagination-Total-Count header
```

Supported filters: `status`, `method`, `search`, comma-separated tag IDs in `tags` (all IDs must match),
`sort=name|updated_at`, plus `page`/`per-page`.

### Search — `GET /accounts/{account_id}/documents/search`

```java
// Lightweight search — same DocumentListItem shape but without the expanded assignment/pages sub-objects.
PaginatedResult<DocumentListItem> hits = client.documents.search(Map.of(
    "search", "invoice", "status", "pending_signature", "expand", "awaiting_certification"));
List<DocumentListItem> waiting = hits.getData().stream()
    .filter(item -> Boolean.TRUE.equals(item.getAwaitingCertification())).toList();
```

A true `awaiting_certification` means all signatures are collected but certification has yet to start.
The status stays `pending_signature` until then. Without the expansion the getter returns null.

### Rename — `PATCH /documents/{document_id}`

```java
DocumentDetails renamed = client.documents.rename(doc.getId(), "Signed contract.pdf");
// Request: { "name": "Signed contract.pdf" }   (required, max 255 chars; allowed before an assignment exists)
// Response data: the full DocumentDetails with the updated name.
```

### Statuses — `GET /documents/statuses`

```java
List<DocumentStatus> statuses = client.documents.statuses();
```

Response `data`:

```json
[
  { "code": "uploaded", "deletable": false },
  { "code": "metadata_ready", "deletable": true },
  { "code": "pending_signature", "deletable": true },
  { "code": "certificated", "deletable": false }
]
```

### Downloads, page image, thumbnail, activities, delete

```java
// GET /documents/{id}/download/{artifact_name}
// After assignment completion/status=certificated: byte[] signed = client.documents.download(doc.getId());
byte[] original = client.documents.download(doc.getId(), "original");
byte[] thumb    = client.documents.thumbnail(doc.getId());            // GET /documents/{id}/thumbnail (JPEG)
byte[] pageImg  = client.documents.downloadPage(doc.getId(), pageId); // GET /documents/{id}/pages/{pid}/download
List<DocumentActivity> log = client.documents.activities(doc.getId());// GET /documents/{id}/activities
List<DocumentActivity> oldestFirst = client.documents.activities(doc.getId(), "id");
```

> `download(id)` requests the `"certificated"` (final signed) artifact, which is only available after the
> document is certificated. For an unsigned document it raises an `ApiException` (HTTP 404,
> "Artefato não está disponível."). Use `download(id, "original")` for the uploaded PDF.

### Verify — `GET /documents/{signature_hash}/verify` (public)

```java
DocumentVerification verification = client.documents.verify(signatureHash);
if (verification.getIsValid()) { /* signed & valid */ }
```

Response `data` (an invalid/unknown hash returns `is_valid: false` with a `message`; counts are
null when the sender hid them; `page_count`/`signer_count`
are strings):

```json
{
  "hash": "FE32EDDA...", "id": "document-id",
  "agreement_code": "550E8400-E29B-41D4-A716-446655440000", "status": "certificated",
  "page_count": "1", "signer_count": "1", "completed_count": 1,
  "completed_at": "2026-01-27T19:27:44Z", "verified_at": "2026-01-27T19:27:46Z",
  "is_valid": true, "message": "", "erased_at": null
}
```

### Public lookup — `GET /public/documents/{document_id}` (no API key)

```java
DocumentDetails info = client.documents.getPublic(documentId);
String pageCount = info.getPageCount();   // "1" (string)
String createdBy = info.getCreatedBy();   // "John Smith"
```

Response `data`:

```json
{ "resource": "document", "id": "doc1", "name": "1.pdf", "page_count": "1", "created_by": "John Smith" }
```

### Send signing token — `PUT /public/documents/{document_id}/send-token`

```java
SendTokenResult sent = client.documents.sendTokenByEmail(documentId, "signer@example.com");
// Request: { "channel": "email", "recipient": "signer@example.com" }
// Response data: { "document": { "resource": "document", "id": "<id>", "name": "contract.pdf",
//   "page_count": 2, "created_by": "Owner" }, "channel": "email", "recipient": "signer@example.com" }
```

`channel` is `email` and `recipient` is the target email address. The document must
be in `pending_signature`.

### Document tags

```java
List<Tag> tags = client.documents.listTags(doc.getId());                       // GET .../{id}/tags
client.documents.appendTags(doc.getId(), List.of("Urgent"));                // POST .../{id}/tags
client.documents.replaceTags(doc.getId(), List.of("Contracts", "Q1"));// PUT  .../{id}/tags
boolean detached = client.documents.detachTag(doc.getId(), tagId);             // {"detached":true}
// append/replace request body: { "tags": ["Urgent"] }; response data: [ { "id": "...", "name": "Urgent" } ]
```

### Signing progress (client-side helpers)

```java
boolean done = client.documents.isFullySigned(doc.getId());
SigningProgress progress = client.documents.getSigningProgress(doc.getId());
System.out.printf("Signed: %d/%d (%.1f%%)%n",
    progress.getSigned(), progress.getTotal(), progress.getPercentage());
// Delete only after documents.statuses() marks the current status deletable:
// client.documents.delete(doc.getId());
// client.documents.delete(doc.getId(), true); // refuse with DocumentAssigned instead of cancelling
```

### Cancel — `PUT /documents/{documentId}/cancel`

```java
DocumentDetails cancelled = client.documents.cancel(doc.getId());   // status: "rejected_by_user"
```

Cancels a document in `pending_signature` or `pending_identity_review` and keeps it, its files and its history.
The request has no body; `data` is the cancelled document. Signers and the owner are notified. A document whose
signers have all signed answers 409 `DocumentClosed`; a document inside an open envelope answers 409
`EnvelopeOpen` (cancel the envelope or remove the document from it). `documents.delete` runs the same
cancellation before deleting.

## Tracked Contracts

Contract tracking is plan-gated. Create or partially update terms on a document with
`PUT /accounts/{accountId}/documents/{documentId}/contract`:

```java
DocumentContractInput terms = new DocumentContractInput()
    .setStatus("active")
    .setCounterpartyName("Example Company")
    .setCounterpartyTaxpayerId("11222333000181")
    .setValue(new BigDecimal("120000.50"))
    .setCurrency("BRL")
    .setStartDate("2026-11-01")
    .setEndDate("2027-10-31")
    .setAutoRenew(true)
    .setRenewalTermMonths(12)
    .setNoticePeriodDays(30)
    .setOwnerId(ownerId)
    .setMetadata(Map.of("crm_stage", "won"))
    .setExternalReferences(List.of(new ContractExternalReference("hubspot", "98765")));

DocumentContractResult saved = client.contracts.set(documentId, terms);
DocumentContract contract = (DocumentContract) saved;
```

Request body (only called setters are sent; a called nullable setter with null clears that property):

```json
{
  "status": "active",
  "counterparty_name": "Example Company",
  "counterparty_taxpayer_id": "11222333000181",
  "value": 120000.50,
  "currency": "BRL",
  "start_date": "2026-11-01",
  "end_date": "2027-10-31",
  "auto_renew": true,
  "renewal_term_months": 12,
  "notice_period_days": 30,
  "owner_id": "member-id",
  "metadata": { "crm_stage": "won" },
  "external_references": [ { "system": "hubspot", "id": "98765" } ]
}
```

Response `data`:

```json
{
  "resource": "document_contract",
  "document_id": "document-id",
  "status": "active",
  "counterparty_name": "Example Company",
  "counterparty_taxpayer_id": "11222333000181",
  "value": 120000.50,
  "currency": "BRL",
  "start_date": "2026-11-01",
  "end_date": "2027-10-31",
  "auto_renew": true,
  "renewal_term_months": 12,
  "notice_period_days": 30,
  "term": 1,
  "owner_id": "member-id",
  "metadata": { "crm_stage": "won" },
  "external_references": [ { "system": "hubspot", "id": "98765" } ],
  "created_at": "2026-10-23T12:00:00Z",
  "updated_at": "2026-10-23T12:00:00Z"
}
```

Read one contract, its family, or a filtered page:

```java
DocumentContractResult one = client.contracts.get(documentId);
DocumentContract family = client.contracts.related(documentId); // includes amendments[]
PaginatedResult<DocumentContract> endingSoon = client.contracts.list(Map.of(
    "status", "active", "ending_within_days", "30", "sort", "end_date", "expand", "document"));
```

Link another document as an amendment, renewal, or termination instrument. The remaining properties are the
delta that will apply after the instrument is certificated:

```java
DocumentContractResult linked = client.contracts.set(amendmentDocumentId,
    new DocumentContractInput()
        .setParentDocumentId(documentId)
        .setRelationType("amendment")
        .setValue(new BigDecimal("130000.00"))
        .setEndDate("2028-06-30"));
```

An instrument read returns `DocumentContractAmendment`:

```json
{
  "resource": "document_contract_amendment",
  "document_id": "amendment-document-id",
  "document_name": "Amendment 1.pdf",
  "parent_document_id": "document-id",
  "relation_type": "amendment",
  "number": null,
  "status": "pending",
  "document_status": "pending_signature",
  "apply_error": null,
  "currency": "BRL",
  "terms": { "value": 130000.00, "end_date": "2028-06-30" },
  "changes": {
    "value": { "from": 120000.50, "to": 130000.00 },
    "end_date": { "from": "2027-10-31", "to": "2028-06-30" }
  },
  "applied_at": null,
  "created_at": "2026-10-24T12:00:00Z",
  "updated_at": "2026-10-24T12:00:00Z"
}
```

Use the last-read timestamp as a write precondition. Renewal names the current term unless it supplies an
explicit later end date, which prevents a repeated call from advancing twice:

```java
DocumentContract renewed = client.contracts.renew(documentId,
    new ContractRenewalPayload().setTerm(contract.getTerm())
        .setValue(new BigDecimal("130000.00")).setUpdatedAt(contract.getUpdatedAt()));

DocumentContract terminated = client.contracts.terminate(documentId,
    new ContractTerminationPayload().setReason("Replaced")
        .setUpdatedAt(renewed.getUpdatedAt()));
```

Contract changes appear in document activities and the eight `document_contract_*` webhook events listed in
the [API reference](API_REFERENCE.md#webhook-deliveries).

## Signers

```java
// Strict create — POST /accounts/{account_id}/signers
Signer signer = client.signers.create(
    new CreateSignerPayload("John Doe", "john@example.com").setWhatsappPhoneNumber("+5548999990000")
        .setGovernmentId("52998224725"));
```

Request:

```json
{ "full_name": "John Doe", "email": "john@example.com", "whatsapp_phone_number": "+5548999990000",
  "government_id": "52998224725" }
```

Response `data`:

```json
{
  "resource": "signer",
  "id": "signer-id",
  "full_name": "John Doe",
  "email": "john@example.com",
  "whatsapp_phone_number": "+5548999990000",
  "has_accepted_terms": false
}
```

`create` always sends the POST and reports duplicate-email validation. Use `findOrCreate` when the application
deliberately wants exact-email reuse; it returns the existing record without updating changed fields.

```java
Signer reusable = client.signers.findOrCreate(
    new CreateSignerPayload("John Doe", "john@example.com"));
Signer existing = client.signers.findByEmail("john@example.com");            // GET .../signers?search=...
Signer fetched  = client.signers.get(signer.getId());                        // GET .../signers/{id}
PaginatedResult<Signer> list = client.signers.list(Map.of("search", "john"));// GET .../signers
client.signers.update(signer.getId(), new UpdateSignerPayload()               // PUT .../signers/{id}
    .setFullName("Johnny Doe")
    .setGovernmentId("39053344705")); // CPF or CNPJ
client.signers.update(signer.getId(), new UpdateSignerPayload().setEmail("")); // clear email
client.signers.delete(signer.getId());                                       // DELETE .../signers/{id}
```

Recover a creation with a saved key, or replace links already sent when correcting a contact:

```java
Signer recovered = client.signers.create(new CreateSignerPayload("John Doe", "john@example.com"), savedKey, null);
client.signers.update(recovered.getId(), new UpdateSignerPayload()
    .setEmail("john.doe@example.com").setCancelPreviousLinks(true));
```

The update sends `{"email":"john.doe@example.com","cancel_previous_links":true}` and returns the signer. It
affects links that open without a code and sends no message, so resend the invitation afterwards. A signer who has
signed keeps their link; in an envelope, once they have signed all its documents.

An empty `email`, `whatsapp_phone_number`, or `government_id` clears it; a Java `null` omits it. The API blocks
changing a channel already verified on an in-flight document, or on an envelope with another of their documents in
flight. Changing an unverified channel rotates pending
access/verification codes, so resend the invitation.

## Assignments

### Create — `POST /documents/{documentId}/assignments`

Save a unique key with the document before sending. Pass the same key only to recover this assignment
after a lost response. The SDK sends a single request per call. The two-argument overload omits the key.
OAuth integrations need both `documents:write` and `documents:read` to recover by key.

```java
var request = new CreateAssignmentPayload().setMethod("virtual")
    .setSignerStrings(signer.getId()).setMessage("Please review and sign")
    .setRequireSignatureImage(true).setReminder("weekly");
Assignment assignment = client.assignments.create(doc.getId(), request, savedKey);
```

For `savedKey = "agreement-01"`, the header is `Idempotency-Key: agreement-01` and the body is

```json
{
  "method": "virtual",
  "signers": [{"id": "signer-id"}],
  "message": "Please review and sign",
  "require_signature_image": true,
  "reminder": "weekly"
}
```

The response returns an [Assignment](API_REFERENCE.md#response-payload-catalog). A repeated key returns
its current state, even if the caller changes the body. HTTP 409 `IdempotencyKeyInUse` means creation is
still running. HTTP 429 `FreePlanEmailLimit` carries a wait time in `getRetryAfterSeconds()`.

```json
{
  "status": 200, "message": "",
  "data": {
    "resource": "assignment", "id": "assignment-id", "document_id": "document-id",
    "created_at": "2026-12-24T10:00:00Z", "sender_email": "owner@example.com",
    "method": "virtual", "expires_at": null, "message": "Please review and sign",
    "signers": [{
      "id": "signer-id", "full_name": "Example Signer", "email": "signer@example.com",
      "verification_method": "Email", "notification_methods": ["Email"], "step": 1,
      "notified": true, "completed": false, "notification_history": []
    }],
    "copy_receivers": [],
    "items": [{
      "id": "item-id", "page": null, "signer": {"id": "signer-id"},
      "field": {"id": "field-id", "name": "Virtual", "type": "virtual"},
      "display_settings": null, "value": null, "completed": false
    }],
    "summary": {
      "signer_count": 1, "completed_count": 0,
      "signers": [{"id": "signer-id", "completed": false}]
    },
    "signing_urls": [{"signer_id": "signer-id", "url": "https://example.com/sign/link", "embedded": false}]
  }
}
```

### Hide signers from each other

On a paid plan, keep each signer from seeing who else signs, and optionally how many people sign.

```java
var privateRequest = new CreateAssignmentPayload().setSignerStrings(firstSignerId, secondSignerId)
    .setHideSigners(true).setHideSignerCount(true);
CostEstimate price = client.assignments.estimateCost(documentId, privateRequest);
Assignment sent = client.assignments.create(documentId, privateRequest, savedKey);
boolean hidden = Boolean.TRUE.equals(sent.getHideSigners());
```

```json
{
  "method": "virtual",
  "signers": [{"id": "signer-a"}, {"id": "signer-b"}],
  "hide_signers": true,
  "hide_signer_count": true
}
```

The response is an [Assignment](API_REFERENCE.md#response-payload-catalog) with `"hide_signers": true` and
`"hide_signer_count": true`. The Free plan returns 403 `PlanRestricted`. `CreateEnvelopePayload` and
`CreateDocumentFromTemplateOptions` have the same setters.

### One contact in two capacities

Use one exact contact ID with two different explicit labels. Keep steps, verification, notification
and embedding identical. Estimate and create with the same signer list.

```java
var roles = List.of(SignerRef.of(signerId).setSignAs("Sign"), SignerRef.of(signerId).setSignAs("Witness"));
var request = new CreateAssignmentPayload().setMethod("virtual").setSigners(roles);
CostEstimate estimate = client.assignments.estimateCost(documentId, request);
if (Boolean.TRUE.equals(estimate.getHasSufficientResources())) {
    Assignment created = client.assignments.create(documentId, request);
    List<SignerCapacity> labels = client.assignments.signerCapacities(documentId);
}
```

Both requests send the following body.

```json
{"method":"virtual","signers":[{"id":"contact","sign_as":"Sign"},{"id":"contact","sign_as":"Witness"}]}
```

The estimate prices one contact. The assignment has one signer and two virtual items. The capacity lookup
returns `[{"signer_id":"contact","sign_as":"Sign"},{"signer_id":"contact","sign_as":"Witness"}]`.
For collect, give each capacity at least one field. Pass the corresponding label as the fourth argument
of `new CollectFieldPlacement(signerId, fieldId, settings, "Witness")`.

### List — `GET /assignments`

```java
// Not document-scoped: the account context travels as the camelCase `accountId` query parameter,
// which the SDK supplies from the client default or the explicit override.
PaginatedResult<Assignment> all = client.assignments.list(Map.of("per-page", "20"));
PaginatedResult<Assignment> other = client.assignments.list(Map.of("per-page", "20"), "other-account-id");
```

### Estimate cost — `POST /documents/{documentId}/assignments/estimate-cost`

```java
CostEstimate cost = client.assignments.estimateCost(doc.getId(),
    new CreateAssignmentPayload()
        .setSigners(List.of(new SignerRef().setId(signerId).setVerificationMethod("Email"))));
if (!cost.getHasSufficientResources()) {
    System.out.println("Blocked: " + cost.getBlockingReason());   // PendingPayment | InsufficientDocuments | InsufficientCredits
}
```

For a qualified ICP-Brasil signature, use `DigitalCertificate` with `method: "virtual"` after storing the
signer's CPF or CNPJ in `government_id`. That signer must be alone in its signing step and the account must have
the feature enabled:

```java
Signer certificateSigner = client.signers.update(signerId,
    new UpdateSignerPayload().setGovernmentId("39053344705"));
CostEstimate certificateCost = client.assignments.estimateCost(doc.getId(),
    new CreateAssignmentPayload().setMethod("virtual").setSigners(List.of(
        new SignerRef().setId(certificateSigner.getId())
            .setVerificationMethod("DigitalCertificate")
            .setNotificationMethods(List.of("Email"))
            .setStep(1))));
```

The digital-certificate signature costs 0.45 credits per signer in addition to any notification cost. Valid
artifact names are `original`, `certificated`, `certificate-page`, `pades`, and `bundle`.
After creating the assignment and completing certificate signing, download the qualified artifact with
`client.documents.download(doc.getId(), "pades")`; an estimate alone does not create that artifact.
Both `assignments.create` and `assignments.estimateCost` reject a certificate signer on `collect` before HTTP.
Catch `ValidationException` and compare `getErrors().get("code")` with
`AssignmentResource.DIGITAL_CERTIFICATE_REQUIRES_VIRTUAL_METHOD`.

Response `data` (typed as `CostEstimate`):

```json
{
  "documents": 1, "credits": 0, "needs_extra_document": false, "extra_document_cost": 0,
  "total_credits": 0, "breakdown": [],
  "document_balance": 67, "credit_balance": 0,
  "has_sufficient_resources": true, "blocking_reason": null, "message": null
}
```

### Expiration, resend, notifications

```java
// PUT /documents/{doc}/assignments/{asg}/reset-expiration  — { "expires_at": "..." }
client.assignments.resetExpiration(doc.getId(), assignment.getId(), "2027-06-30T00:00:00Z");
// SDK extension: pass null (or use clearExpiration) to send { "expires_at": null }.
client.assignments.clearExpiration(doc.getId(), assignment.getId());

// PUT .../assignments/{asg}/signers/{signerId}/resend  -> ResendResult { is_sent, document_id, signer_id }
ResendResult resent = client.assignments.resendNotification(doc.getId(), assignment.getId(), signer1.getId());

// POST .../assignments/{asg}/signers/{signerId}/estimate-resend-cost
ResendCostEstimate resendCost = client.assignments.estimateResendCost(doc.getId(), assignment.getId(), signer1.getId());
// Documented response: CostEstimate fields such as total_credits and has_sufficient_resources.
// Also accepted: { "total": 0, "breakdown": [ { "code": "NotificationEmailResend",
//                    "name": "Email Notification Resend", "cost": 0 } ],
//                  "credit_balance": 0, "has_sufficient_credits": true }
// getTotal() and getHasSufficientCredits() read either accepted form.

// GET .../assignments/{asg}/whatsapp-notifications
List<WhatsappNotification> notifications = client.assignments.whatsappNotifications(doc.getId(), assignment.getId());
// data: [ { "sent_at": "2026-11-14T20:49:54Z", "header": "Documento para assinatura: contrato.pdf",
//           "body": "...", "buttons": [ { "text": "Abrir documento" } ],
//           "phone_number": "+5548999990000", "signer_id": "signer-id" } ]
// getSentAt() returns the send time in Unix seconds.
```

### Signer-facing (authorised via `signer-access-code` query param)

```java
// POST .../assignments/{asg}  — submit collect-method field values (entries is a JSON array)
client.assignments.signEntries(documentId, assignmentId, signerAccessCode, List.of(
    new AssignmentSignEntry("item-1", "field-1", "page-1", "John Doe")));
// For a virtual assignment use this call instead, with an empty array.
// client.assignments.sign(documentId, assignmentId, signerAccessCode, List.of());

// Mutually exclusive alternative (do not run after signEntries): PUT .../assignments/{asg}/reject
// client.assignments.decline(documentId, assignmentId, signerAccessCode, "Not happy with clause 3");
```

> To fetch the assignment as a signer, use `client.signerSelf.getSign(signerAccessCode)` (`GET /sign`), which
> returns a `DocumentDetails` whose `getAssignment()` / `getCurrentSigner()` carry the assignment view. (There
> is no standalone `GET /documents/{id}/assignments/{id}` endpoint.)

### Signature images

Use `setRequireSignatureImage(true)` on the assignment, envelope, template options or upload helper
to require a saved signature for virtual signing. This applies to scheduled sends too. A document added
later inherits the envelope setting. Save the setting with your request. It is a creation option.

After verification and confirmation, let the signer choose whether to use an existing image or provide a
new one. An existing signature satisfies the requirement. Collect signing also needs initials. Skip image
capture for `DigitalCertificate`.

```java
Signer self = client.signerSelf.getSelf(signerAccessCode);
boolean hasImage = signerChoseSavedImage && Boolean.TRUE.equals(self.getHasSignature());
if (signerProvidedNewImage) {
    client.signerSelf.uploadSignature(signerAccessCode, signatureBytes, "signature", reuseChoice);
    hasImage = true;
}
if (hasImage && termsAccepted && signerConfirmed && (!mustScroll || reachedEnd)) {
    client.assignments.signEntries(documentId, assignmentId, signerAccessCode, List.of(), reachedEnd);
}
```

`POST /signature?type=signature&reuse=false` takes the raw PNG or JPEG as its body. Send the signer
access code as the only credential. A null `reuseChoice` omits `reuse` and preserves the existing choice.
The response is `{"status":200,"message":"","data":[]}`. Virtual signing sends `[]` to
`POST /documents/{documentId}/assignments/{assignmentId}`. Both this request and
`PUT /signers/documents/sign-multiple` can return HTTP 400 with the following refusal.

```json
{"status":400,"message":"Signature image required.","code":"SignatureMissing","data":null}
```

Prompt the signer for the missing image and ask them to confirm again. For `InitialsMissing`, use
`type=initial`. Replacing an image applies to future signatures and leaves completed signatures intact.

### Require scrolling before signing

Set `request.setRequireScrollToEnd(true)` before `assignments.create` or `assignments.schedule`. The
assignment body gains `"require_scroll_to_end":true`. After verifying the signer and confirming terms,
request the flag with `GET /sign?expand=require_scroll_to_end` using the signer code. The open
[signing view](API_REFERENCE.md#response-payload-catalog) includes `require_scroll_to_end`.

```java
DocumentDetails view = client.signerSelf.getSign(signerAccessCode, null, "require_scroll_to_end", null);
boolean required = Boolean.TRUE.equals(view.getRequireScrollToEnd());
boolean closed = Boolean.TRUE.equals(view.getSignerAccessClosed()); // closed views carry no assignment
if (!closed && signerConfirmed && (!required || reachedEnd)) {
    client.assignments.signEntries(view.getId(), view.getAssignment().getId(), signerAccessCode,
            List.of(), reachedEnd);
}
```

Set `reachedEnd` from the viewer's scroll event for the current document. True adds `scrolled_to_end=true`
to the query and leaves the virtual body `[]` or collect array unchanged. For multiple virtual documents,
`signerSelf.signMultiple(code, ids, allReachedEnd)` sends `{"document_ids":["d1","d2"]}`. Only pass true
if the signer reached the end of every document. Both calls return void. A missing required declaration
raises `ApiException` with HTTP 400 and code `ScrollToEndRequired`.

### Approvals, handoffs and replacements

On paid plans, add a review before signing and allow a one-time transfer. Use the same options for
pricing and sending. The two contacts below must already exist in the workspace.

```java
CreateAssignmentPayload request = new CreateAssignmentPayload().setMethod("virtual")
    .setSignerIds(List.of("signer-id"))
    .setApprovers(List.of(new Approver("reviewer-id", "Email")))
    .setAllowHandoff(true);
CostEstimate cost = client.assignments.estimateCost(documentId, request);
if (!Boolean.TRUE.equals(cost.getHasSufficientResources())) {
    throw new IllegalStateException(cost.getBlockingReason());
}
Assignment assignment = client.assignments.create(documentId, request);
```

The two POST bodies are identical here. Their responses are
[`CostEstimate` and `Assignment`](API_REFERENCE.md#response-payload-catalog).

```json
{
  "method": "virtual",
  "signers": [{"id": "signer-id"}],
  "approvers": [{"id": "reviewer-id", "verification_method": "Email"}],
  "allow_handoff": true
}
```

After verification and confirmation, read `GET /signers/workflow?signer-access-code={code}`.
This request has no body. An approver receives the following data.

```json
{"role":"approver","handoff":null}
```

Show the document to the reviewer. Submit only their explicit decision. The approval path sends
`POST /signers/approve?signer-access-code={code}` with `{"scrolled_to_end":true}` if the reviewer
reached the end, or `{"scrolled_to_end":false}` otherwise. Honor the document's scroll requirement.

```java
SignerWorkflow workflow = client.signerSelf.getWorkflow(code);
if ("approver".equals(workflow.role()) && reviewerConfirmed && (!mustScroll || reachedEnd)) {
    client.signerSelf.approve(code, reachedEnd);
}
```

To reject, call `client.assignments.decline(documentId, assignmentId, code, reason)`. A rejection
stops the document. Once every reviewer approves, the signers begin their steps.

A signer who can hand off the pending documents receives a preview in the workflow response.
An envelope can have multiple pending documents. Set `CreateEnvelopePayload.setAllowHandoff(true)`
when estimating and creating the envelope. Only assignments can have approvers.

```json
{
  "role":"signer",
  "handoff":{
    "documents":[{"id":"doc-b","name":"Terms.pdf"},{"id":"doc-a","name":"Annex.pdf"}],
    "channels":["Email"],
    "credits":0
  }
}
```

Show the preview and obtain the signer's confirmation before transferring. The new recipient
must have a new address or number for the channel shown. Never reuse the original signing link.

```java
SignerReplacementPreview scope = client.signerSelf.getWorkflow(signerCode).handoff();
if (scope != null && signerConfirmedTransfer) {
    client.signerSelf.handoff(signerCode, scope.documentIds(),
        new CreateSignerPayload("New Recipient", "recipient@example.com"), "Change of representative");
}
```

`POST /signers/handoff?signer-access-code={code}` takes this body for email. For Whatsapp, supply
`whatsapp_phone_number` through `setWhatsappPhoneNumber` on a recipient created with just a name.

```json
{
  "document_ids":["doc-b","doc-a"],
  "full_name":"New Recipient",
  "email":"recipient@example.com",
  "reason":"Change of representative"
}
```

A sender uses workspace credentials to select an existing contact. The preview request
`GET /documents/{documentId}/signers/{signerId}/replacement` takes no body. Its data includes
the invitation price for the pending step.

```json
{"documents":[{"id":"doc-b","name":"Terms.pdf"}],"channels":["Email"],"credits":0}
```

```java
SignerReplacementPreview preview = client.assignments.previewReplacement("doc-b", "signer-id");
if (senderConfirmedReplacement) {
    client.assignments.replaceSigner("doc-b", "signer-id", preview.documentIds(), "new-id",
        "Change of representative", preview.credits());
}
```

`POST /documents/{documentId}/signers/{signerId}/replacement` uses the original signer in the
path and the new contact in the body. Pass null to omit the credit ceiling.

```json
{"document_ids":["doc-b"],"signer_id":"new-id","reason":"Change of representative","max_total_credits":0}
```

Approval, handoff and replacement each return `{"status":200,"message":"","data":[]}` on success.
On 409, refresh the scope and ask for a new decision. Never replay the old request. Handle
`document_approved`, `approval_rejected`, `signer_handoff` and `signer_replaced` once per webhook ID.

## Biometric identity verification

Select `IdDocumentFaceMatchBasic` on `SignerRef` (or `TemplateSigner`) after storing a valid CPF on the signer.
The account must have the feature. Estimate the fee with `assignments.estimateCost` or
`documents.estimateCostFromTemplate`; choose exactly one Email or Whatsapp notification.

```java
CreateAssignmentPayload biometric = new CreateAssignmentPayload().setSigners(List.of(
    SignerRef.of(signerId).setVerificationMethod("IdDocumentFaceMatchBasic")
        .setNotificationMethods(List.of("Email"))));
CostEstimate price = client.assignments.estimateCost(documentId, biometric);
// Create only after confirming feature availability, resources, and permission to send the invitation.
```

The signer-facing methods require a signer access code and carry no workspace credential:

```java
IdentityVerificationStatus state = client.signerSelf.getIdentityVerification(signerAccessCode);
if (state.canStart()) {
    // Run only after this signer explicitly consents to biometric processing.
    IdentityVerificationSession session = client.signerSelf.startIdentityVerification(signerAccessCode, true);
    redirectSignerTo(session.url());
}
```

`redirectSignerTo` is your application's browser redirect. Open the returned URL unchanged, including its
fragment. It is a bearer link: keep it out of logs and browser storage. `toString()` redacts it.

Request and response payloads (the SDK returns only `data`):

```jsonc
// GET /signers/identity-verification?signer-access-code=...
{"status":200,"message":"","data":{
  "can_start":false,"status":"Pending","url":"https://example.invalid/c/session#t=opaque",
  "expires_at":"2026-12-01T00:00:00Z","completed_at":null
}}
// POST /signers/identity-verification?signer-access-code=...
{"consent":true}
{"status":200,"message":"","data":{
  "id":"verification-id","url":"https://example.invalid/c/session#t=opaque",
  "expires_at":"2026-12-01T00:00:00Z"
}}
```

`can_start` is true before a session exists or after an unused capture link expires. Pending, InReview,
Approved, Declined, and Abandoned sessions cannot restart; resending an invitation preserves the session.
Declined or Abandoned requires a new document and assignment. Starting again after Expired does not bill again.
InReview permits signing while holding certification. Once all signers finish, the document stays in
`pending_identity_review` until every open review is approved.

Account reviewers use workspace credentials:

```java
SignerIdentityReview review = client.assignments.getIdentityVerification(documentId, assignmentId, signerId);
if ("InReview".equals(review.status()) && review.images().contains("face")) {
    byte[] face = client.assignments.downloadIdentityVerificationImage(documentId, assignmentId, signerId, "face");
    // Display only to the authorized account reviewer; keep evidence private.
}
// Only after the authorized reviewer explicitly decides:
// client.assignments.reviewIdentityVerification(documentId, assignmentId, signerId, "Approved", "Private note");
// Alternative: "Rejected" cancels the document and notifies all signers and copy receivers.
```

`GET .../identity-verification` and `POST .../identity-verification/review` return this complete `data` shape:

```json
{
  "id":"verification-id",
  "status":"InReview",
  "provider":"AssinafyVerify",
  "verification_method":"IdDocumentFaceMatchBasic",
  "reason_codes":[{"code":"NAME_MISMATCH","description":"Name differs"}],
  "evidence_available":true,
  "expected":{"name":"Example Signer","cpf":null},
  "document":{"type":"CNH","name":"EXAMPLE SIGNER","cpf":null},
  "matches":{"cpf":true,"name":0.5217,"birth_date":null},
  "checks":[{"name":"name","result":"review","score":0.5217,"reasons":["NAME_MISMATCH"]}],
  "images":["document_front","document_back","face"],
  "ruleset_version":"2026-10-12.2",
  "evidence_sha256":"sha256-of-evidence",
  "reviewed_by":null,
  "reviewed_at":null,
  "review_note":null,
  "completed_at":null
}
```

A decision sends `{ "decision": "Approved" }` or `{ "decision": "Rejected", "note": "Private note" }`.
`note` is optional and limited to 2000 characters. The response records `reviewed_by: { "id", "name" }`,
`reviewed_at`, `review_note`, and `completed_at`; `images` is empty after a decision. A rejected verification
has status `Declined`. Review images are `document_front`, `document_back`, `document_pdf`, or `face`,
returned as JPEG, PNG, or PDF bytes; they return 404 after the review closes.

Process `signer_identity_verified`, `signer_identity_verification_failed`, `signer_identity_review_required`,
`signer_identity_review_approved`, and `signer_identity_review_rejected` idempotently. Direct provider approval
keeps its evidence summary in the verified activity; the review endpoint has no evidence for that case.

## Webhooks

### Webhook endpoints

An account has one endpoint, or up to three on paid plans.

```java
// POST /accounts/{account_id}/webhooks/endpoints
WebhookEndpoint endpoint = client.webhooks.createEndpoint(new WebhookEndpointPayload()
    .setUrl("https://example.com/webhooks/assinafy")
    .setEmail("ops@example.com")
    .setEvents(List.of("document_ready", "signer_signed_document"))
    .setName("ERP")
    .setSigningEnabled(true));
```

Request:

```json
{
  "url": "https://example.com/webhooks/assinafy",
  "email": "ops@example.com",
  "events": ["document_ready", "signer_signed_document"],
  "name": "ERP",
  "signing_enabled": true
}
```

Creation response `data` (`secret` appears only here and in an `updateEndpoint` that turns signing on;
`listEndpoints`, `getEndpoint` and other updates omit it):

```json
{
  "resource": "activity_event_subscription",
  "id": "65f1c2a9b3e4d5f60718293a4b5c6d7e",
  "name": "ERP",
  "url": "https://example.com/webhooks/assinafy",
  "email": "ops@example.com",
  "events": ["document_ready", "signer_signed_document"],
  "is_active": true,
  "is_held": false,
  "held_since": null,
  "signing_enabled": true,
  "secret": "whsec_creation_secret",
  "created_at": "2026-10-01T12:00:00Z",
  "updated_at": "2026-10-01T12:00:00Z"
}
```

```java
List<WebhookEndpoint> all = client.webhooks.listEndpoints();          // GET .../webhooks/endpoints, oldest first
List<WebhookEndpoint> exact = client.webhooks.listEndpointsByUrl(endpoint.url()); // GET .../endpoints?url=...
client.webhooks.getEndpoint(endpoint.id());                           // GET .../webhooks/endpoints/{id}
client.webhooks.updateEndpoint(endpoint.id(),                         // PUT .../webhooks/endpoints/{id}
    new WebhookEndpointPayload().setActive(false));                   // Request: { "is_active": false }
String secret = endpoint.secret();                                  // returned once on creation; store it now
// API key or user session only:
String retrieved = client.webhooks.getEndpointSecret(endpoint.id()); // GET .../{id}/secret → { "secret": "whsec_..." }
String rotated = client.webhooks.rotateEndpointSecret(endpoint.id()); // POST .../{id}/secret/rotate
secret = rotated;                                                    // rotation takes effect immediately
client.webhooks.deleteEndpoint(endpoint.id());                        // DELETE .../webhooks/endpoints/{id}
// Alternative: client.webhooks.deleteEndpointByUrl(endpoint.url());     // DELETE .../webhooks/endpoints?url=...
```

OAuth apps receive the secret on signed endpoint creation and can rotate it with `webhooks:write`.
Retrieval still requires an API key or user session. Store each endpoint’s secret separately.

### Verifying a signed delivery

```java
WebhookVerifier verifier = new WebhookVerifier(secret);   // build once per endpoint; thread-safe

// Inside the HTTP handler, with the raw body exactly as received:
WebhookEvent event = verifier.verify(
    headers.get("webhook-id"), headers.get("webhook-timestamp"), headers.get("webhook-signature"), rawBody);
switch (event.event()) {
    case "signer_signed_document" -> onSigned((String) event.object().get("id"));
    case "document_ready" -> onCertified((String) event.object().get("id"));
    default -> { }                                        // ignore future event types
}
```

`verify` throws `ValidationException` when the signature does not match, the timestamp is more than five minutes
from the local clock, or a header is missing. Deduplicate on `webhook-id`.

Connection failures, timeouts, 408, 429, and 5xx responses receive up to six attempts about ten minutes
apart. After ten failed deliveries in a row, `is_held` becomes true and the API probes the endpoint after 3,
15, and 60 minutes, then every 6 hours. A successful probe delivers missed events oldest first. Dispatch
history exposes `webhook_id`, `attempt`, `kind` (`scheduled`, `probe`, or `manual`), and `will_retry`.

### Legacy subscription

The subscription operations act on the account's oldest endpoint.

```java
// Register / replace — PUT /accounts/{account_id}/webhooks/subscriptions
WebhookSubscription sub = client.webhooks.register(
    new RegisterWebhookPayload("https://example.com/webhooks/assinafy", "admin@example.com")
        .setEvents(List.of("document_ready", "signer_signed_document", "document_processing_failed")));
```

Request:

```json
{
  "url": "https://example.com/webhooks/assinafy",
  "email": "admin@example.com",
  "events": ["document_ready", "signer_signed_document", "document_processing_failed"],
  "is_active": true
}
```

Response `data` (also returned by `getSubscription()`):

```json
{
  "events": ["document_ready", "signer_signed_document", "document_processing_failed"],
  "is_active": true,
  "is_held": false,
  "held_since": null,
  "url": "https://example.com/webhooks/assinafy",
  "email": "admin@example.com",
  "updated_at": "2026-06-05T20:46:43Z"
}
```

```java
WebhookSubscription current = client.webhooks.getSubscription();    // inactive object if none is configured
client.webhooks.update(new RegisterWebhookPayload(sub.getUrl(), sub.getEmail())
    .setEvents(sub.getEvents()).setActive(sub.isActive()));          // PUT is create-or-replace
client.webhooks.inactivate();                                       // PUT .../webhooks/inactivate (stop deliveries)
List<WebhookEventTypeInfo> types = client.webhooks.listEventTypes();// GET /webhooks/event-types
PaginatedResult<WebhookDispatch> dispatches = client.webhooks.listDispatches(   // GET /accounts/{id}/webhooks
    new ListDispatchesParams().setEndpointId(endpointId).setDelivered(false).setSort("-created_at").setPerPage(20));
client.webhooks.retryDispatch(dispatchId);                          // POST .../webhooks/{dispatchId}/retry
```

The receiver gets a JSON `POST` with `{id, event, message, payload, origin, created_at, subject, object,
account_id}`. See [Webhook deliveries](API_REFERENCE.md#webhook-deliveries) for all 41 event types and their
event-specific payload keys.

## Tags

```java
PaginatedResult<Tag> tags = client.tags.list(Map.of("search", "contract")); // GET /accounts/{id}/tags
Tag created = client.tags.create(new CreateTagPayload("Contracts").setColor("ff8800")); // POST .../tags
// Request: { "name": "Contracts", "color": "ff8800" }   (name max 64 chars)
Tag updated = client.tags.update(created.getId(),                           // PUT .../tags/{tagId}
    new UpdateTagPayload().setName("Sales Contracts").clearColor());        // clearColor() sends "color": null
boolean deleted = client.tags.delete(updated.getId(), true);                 // {"deleted":true}
```

Request only the usage fields needed. Pass null for the configured workspace when using these overloads.

```java
var usage = Map.of("expand", "in_use,documents_count,templates_count,default_for_templates_count");
Tag label = client.tags.create(new CreateTagPayload("Renewals"), usage, null);
List<Tag> attached = client.documents.appendTags(doc.getId(), List.of(label.getName()), usage, null);
List<Tag> current = client.documents.listTags(doc.getId(), usage, null);
Tag renamed = client.tags.update(label.getId(), new UpdateTagPayload().setName("Renewed"), usage, null);
```

The create body is `{"name":"Renewals"}`. Update sends `{"name":"Renewed"}`. An expanded tag has this
shape in `data` or as a list item. The `resource` field can be absent on list items.

```json
{
  "resource":"tag","id":"tag-id","name":"Renewed","color":null,
  "created_at":"2026-12-01T10:00:00Z","updated_at":"2026-12-01T10:01:00Z",
  "in_use":true,"documents_count":1,"templates_count":0,"default_for_templates_count":0
}
```

## Field Definitions

```java
FieldDefinition field = client.fields.create(new CreateFieldPayload("text", "Reference").setRequired(true));
```

Request `POST /accounts/{account_id}/fields`: `{ "type": "text", "name": "Reference", "is_required": true }`.
Response `data`:

```json
{
  "resource": "field_definition", "id": "1031ff7e475f33e11d21b55f6ebd",
  "name": "Reference", "type": "text", "regex": null,
  "is_pre_defined": false, "is_active": true, "is_required": true,
  "is_standard": false, "is_read_only": false, "is_visible": true
}
```

```java
PaginatedResult<FieldDefinition> fields = client.fields.list(Map.of("include_standard", "true")); // GET .../fields
FieldDefinition one = client.fields.get(field.getId());                  // GET .../fields/{id}
client.fields.update(field.getId(), new UpdateFieldPayload().setName("Internal Reference")); // PUT .../fields/{id}
List<FieldTypeInfo> fieldTypes = client.fields.listTypes();              // GET /field-types
```

Validate — `POST /accounts/{account_id}/fields/{field_id}/validate` (body `{ "value": ... }`):

```java
FieldValidationResult validation = client.fields.validateAsWorkspace(field.getId(), "ABC-123");
// As a signer: client.fields.validate(field.getId(), "ABC-123", signerAccessCode) sends only the code.
// Response data: { "type": "text", "success": true, "error_message": "" }

List<FieldValidationResult> results = client.fields.validateMultipleAsWorkspace(List.of(
    new FieldValidationPayload(field.getId(), "ABC-123")));
// Request: [ { "field_id": "<id>", "value": "ABC-123" } ]
// Response data: [ { "field_id": "<id>", "type": "text", "success": true, "error_message": "" } ]
client.fields.delete(field.getId()); // DELETE only after validation is complete
```

Create a pick-one field and a required checkbox, then validate the exact values before signing.

```java
FieldDefinition period = client.fields.create(new CreateFieldPayload("choice", "Billing")
    .setChoices(List.of("Monthly", "Yearly")).setDisplay("radio"));
FieldDefinition consent = client.fields.create(new CreateFieldPayload("checkbox", "Accepted").setRequired(true));
var values = client.fields.validateMultipleAsWorkspace(List.of(
    new FieldValidationPayload(period.getId(), "Monthly"), new FieldValidationPayload(consent.getId(), true)));
client.fields.update(period.getId(), new UpdateFieldPayload().setDisplay(null)); // {"display":null}
```

The two create requests send `{"type":"choice","name":"Billing","choices":["Monthly","Yearly"],"display":"radio"}`
and `{"type":"checkbox","name":"Accepted","is_required":true}`. Their respective `data` objects are shown below.
The update returns the choice definition with `"display":"menu"`.

```json
[
  {"resource":"field_definition","id":"period","name":"Billing","type":"choice",
   "choices":["Monthly","Yearly"],"display":"radio","regex":null,"is_pre_defined":false,
   "is_active":true,"is_required":true,"is_standard":false,"is_read_only":false,"is_visible":true},
  {"resource":"field_definition","id":"accepted","name":"Accepted","type":"checkbox","regex":null,
   "is_pre_defined":false,"is_active":true,"is_required":true,"is_standard":false,
   "is_read_only":false,"is_visible":true}
]
```

Rename a field or change whether it is required for one document, without editing its definition:

```java
var placement = new CollectFieldPlacement(signerId, fieldId,
    new DisplaySettings(69, 282, 421, 45, 22), null, "Job title", false);
var collect = new CreateAssignmentPayload().setMethod("collect")
    .setCollectEntries(List.of(new CollectAssignmentEntry(pageId, List.of(placement))));
Assignment assignment = client.assignments.create(documentId, collect, savedKey);
String shownName = assignment.getItems().getFirst().getFieldName(); // "Job title"
```

```json
{
  "method": "collect",
  "entries": [{
    "page_id": "page-id",
    "fields": [{
      "signer_id": "signer-id", "field_id": "field-id",
      "field_name": "Job title", "field_required": false,
      "display_settings": {"left": 69.0, "top": 282.0, "width": 421.0, "height": 45.0, "fontSize": 22.0}
    }]
  }]
}
```

For immediate collect creation, the placed fields can identify the signers. Supply explicit signers for
estimates and scheduling. Use the actual assignment item IDs and the signer's selected values. Submit only
after verification, image upload and explicit consent. The signing request body is a JSON array with
camelCase keys. The SDK checks the success envelope and returns void.

```java
client.assignments.sign(documentId, assignmentId, signerAccessCode, List.of(
    new AssignmentSignEntry(periodItemId, period.getId(), pageId, selectedOption),
    Map.of("itemId", consentItemId, "fieldId", consent.getId(), "pageId", pageId, "value", checked)));
```

```json
[
  {"itemId":"item-a","fieldId":"period","pageId":"page-id","value":"Monthly"},
  {"itemId":"item-b","fieldId":"accepted","pageId":"page-id","value":true}
]
```

## Templates

```java
PaginatedResult<TemplateListItem> templates = client.templates.list(Map.of(
    "search", "NDA", "status", "Ready", "tags", "legal,hr", "sort", "-updated_at"));
TemplateDetails template = client.templates.get(templateId);                  // GET .../templates/{id}
TemplateRole signerRole = template.getRoles().stream()
    .filter(role -> "Signer".equals(role.getAssignmentType())).findFirst().orElseThrow();

var options = new CreateDocumentFromTemplateOptions()
    .setName("NDA - Example Signer").setRequireSignatureImage(true)
    .setTemplateEditorFields(List.of(new TemplateEditorField(editorFieldId, "Example Signer")))
    .setTags(List.of("Generated"));
var signers = List.of(new TemplateSigner(signerRole.getId(), signerId).setSignAs("Buyer")
    .setVerificationMethod("Email").setNotificationMethods(List.of("Email")).setStep(1));
CostEstimate cost = client.documents.estimateCostFromTemplate(templateId, signers, options, null);
if (!Boolean.TRUE.equals(cost.getHasSufficientResources())) {
    throw new IllegalStateException(cost.getBlockingReason());
}
DocumentDetails doc = client.documents.createFromTemplate(templateId, signers, options);

// Without an ID, the account signer is found or created by email.
DocumentDetails createdByEmail = client.documents.createFromTemplate(templateId,
    List.of(new TemplateSigner(signerRole.getId())
        .setEmail("signer@example.com").setName("Example Signer")
        .setWhatsappPhoneNumber("+5548999990000")), options);
```

Template calls do not carry the assignment method; the server derives it from placed fields and rejects a
certificate signer whose role has placed fields. The server enforces certificate-exclusive steps on creation.
Use a template with one signing role for this example. With more signing roles, provide one
mapping per role. Editor roles take none; send a value for every editor field through `setTemplateEditorFields`.
The estimate omits contact details and the idempotency header. It returns the same
[CostEstimate](API_REFERENCE.md#response-payload-catalog) as assignment pricing. The image requirement
does not change the cost.

```json
{
  "require_signature_image": true,
  "signers": [{"role_id":"<role>","verification_method":"Email","notification_methods":["Email"],"sign_as":"Buyer","step":1}]
}
```

The `createFromTemplate` request body:

```json
{
  "signers": [
    { "role_id": "<role>", "id": "<signer>", "verification_method": "Email",
      "notification_methods": ["Email"], "step": 1, "sign_as": "Buyer" }
  ],
  "name": "NDA - Example Signer",
  "require_signature_image": true,
  "editor_fields": [ { "field_id": "<editorField>", "value": "Example Signer" } ],
  "tags": ["Generated"]
}
```

Creation returns [DocumentDetails](API_REFERENCE.md#response-payload-catalog) with `status: uploaded`
and `assignment: null`. Wait for `assignment_created` or read the document until `pending_signature`.
Handle `document_processing_failed` or status `failed` before offering a signing link.

## Signer Self-Service (authorised via `signer-access-code`)

```java
VerifyEmailResponse verified = client.signerSelf.verifyEmail(codeEnteredBySigner, signerAccessCode);
Signer self = client.signerSelf.getSelf(signerAccessCode);            // GET /signers/self
boolean canReuse = Boolean.TRUE.equals(self.getSignatureReusable());  // is_signature_reusable
// PUT /documents/{id}/signers/confirm-data — current success data: [], represented by null
Signer confirmed = client.signerSelf.confirmSignerData(documentId, signerAccessCode,
    new ConfirmSignerDataPayload()
        .setEmail("signer@example.com").setHasAcceptedTerms(termsAccepted));
// Request: { "email": "signer@example.com", "has_accepted_terms": true }
DocumentDetails signingView = client.signerSelf.getSign(signerAccessCode);
Signer current = signingView.getCurrentSigner();
client.signerSelf.stopReminders(signerAccessCode); // PUT /signers/stop-reminders, empty request and data []

// Collect signing needs both images, including forms without an initials field.
client.signerSelf.uploadSignature(signerAccessCode, signatureBytes, "signature");
client.signerSelf.uploadSignature(signerAccessCode, initialBytes, "initial");
byte[] saved = client.signerSelf.downloadSignature(signerAccessCode, "signature"); // GET /signature/{type}
```

### Signer documents

To display a document by ID, pass only the code for its signer. The SDK supplies `signer-access-code`
on all four GET requests. They have no request body. The JSON response from `GET /documents/{documentId}`
contains [DocumentDetails](API_REFERENCE.md#response-payload-catalog) with only this signer's assignment items.
The other three calls return raw bytes for the original document. Signed renders require workspace access.

```java
DocumentDetails view = client.documents.detailsAsSigner(documentId, signerAccessCode);
byte[] thumbnail = client.documents.thumbnailAsSigner(documentId, signerAccessCode);
String pageId = view.getPages().getFirst().getId();
byte[] pageImage = client.documents.downloadPageAsSigner(documentId, pageId, signerAccessCode);
byte[] pdf = client.documents.downloadOriginalAsSigner(documentId, signerAccessCode);
```

For compact results use `GET /signers/{signerId}/documents/search`. The body is empty and the response
is a `data` array of documents with [pagination headers](API_REFERENCE.md#json-envelopes-binary-responses-pagination-and-retries).
The SDK sends `perPage` as `per-page`. The workspace form accepts tag IDs and rejects signer credentials in the map.

```java
var filters = Map.of("search", "invoice", "method", "virtual", "status", "pending_signature",
    "sort", "-updated_at", "page", "2", "perPage", "10");
var page = client.signerSelf.searchDocumentsPage(signerId, signerAccessCode, filters);
var tagged = client.signerSelf.searchDocumentsPageAsWorkspace(signerId, Map.of("tags", tagId));
```

```java
// GET /signers/{id}/document — current document; data includes a top-level "current_signer" object
DocumentDetails currentDoc = client.signerSelf.getCurrentDocument(signerId, signerAccessCode);
Signer who = currentDoc.getCurrentSigner();

// GET /signers/{id}/documents (pagination via page/per-page)
PaginatedResult<DocumentDetails> mine = client.signerSelf.listDocuments(
    signerId, signerAccessCode, Map.of("envelope_id", envelopeId, "page", "1", "per_page", "20"));

// A false flag directs the signer to the document's own link for its required checks.
List<DocumentDetails> readable = mine.getData().stream()
    .filter(item -> Boolean.TRUE.equals(item.getReadable())).toList();

// GET /signers/{id}/documents/search — search the signer's documents by term
PaginatedResult<DocumentDetails> found = client.signerSelf.searchDocuments(signerId, signerAccessCode, "invoice");
PaginatedResult<DocumentDetails> inEnvelope = client.signerSelf.searchDocuments(
    signerId, signerAccessCode, "invoice", envelopeId);

// The same two routes with the workspace's API key or bearer token (the signer must belong to the workspace)
PaginatedResult<DocumentDetails> asWorkspace = client.signerSelf.listDocumentsAsWorkspace(signerId, Map.of());
PaginatedResult<DocumentDetails> foundAsWorkspace = client.signerSelf.searchDocumentsAsWorkspace(signerId, "invoice");

// GET /signers/{id}/documents/{docId}/download/original?signer-access-code=...
// A signer access code downloads only the original PDF; the signed copy arrives through the
// certified-copy token (downloadCertifiedCopy).
byte[] original = client.signerSelf.downloadDocument(signerId, documentId, "original", signerAccessCode);

// PUT /signers/documents/sign-multiple    — { "document_ids": ["..."] }
client.signerSelf.signMultiple(signerAccessCode, List.of(doc1.getId(), doc2.getId()));
// PUT /signers/documents/decline-multiple — { "document_ids": ["..."], "decline_reason": "..." }
// Mutually exclusive alternative (do not run for doc1/doc2 after signMultiple):
// client.signerSelf.declineMultiple(signerAccessCode, List.of(doc1.getId()), "Reason");
```

## High-level helper

```java
UploadAndRequestSignaturesResult result = client.uploadAndRequestSignatures(
    new UploadAndRequestSignaturesOptions(
        new File("contract.pdf"),
        List.of(
            new UploadAndRequestSignaturesSigner("John Doe", "john@example.com"),
            new UploadAndRequestSignaturesSigner("Jane Smith", "jane@example.com")
                .setWhatsappPhoneNumber("+5548999990000")))
    .setMessage("Please sign this contract").setRequireSignatureImage(true)
    .setExpiresAt("2026-12-31T00:00:00Z"));

DocumentDetails document = result.getDocument();   // uploaded + waited until ready
Assignment assignment = result.getAssignment();    // created virtual assignment
List<String> signerIds = result.getSignerIds();
```

This helper uploads the file, waits until it is processable, deliberately reuses signers by exact email when
present, and creates a `virtual` assignment. If a later step fails, the helper requests deletion with
`unassigned_only=true`. An assigned document survives even when the response was lost. Account-scoped
signers remain reusable and are never deleted automatically because another
workflow may already reference them. Cleanup errors are attached to the original exception as suppressed
exceptions.

## Error Handling

```java
import com.assinafy.sdk.exceptions.*;

try {
    DocumentDetails doc = client.documents.upload(new File("contract.pdf"));
} catch (ValidationException e) {
    // Local input/configuration or workflow-state failure (invalid file, missing ID, poll timeout, etc.).
    // Server validation failures come back as an ApiException with getStatusCode() == 400 and a message.
    System.err.println("Validation: " + e.getMessage());
} catch (ApiException e) {
    // API returned an error (HTTP non-2xx or an error envelope) — includes server-side 400 validation errors
    System.err.println("API " + e.getStatusCode() + " " + e.getCode() + ": " + e.getMessage());
    for (ApiException.FieldError field : e.getErrors()) {   // empty when none; field() is null for the whole request
        System.err.println("  " + field.field() + " " + field.code() + ": " + field.message());
    }
    System.err.println("Body: " + e.getResponseBody());
    if (e.getOAuthError() != null) {
        // RFC 6749 code: invalid_grant, invalid_client, invalid_target, unsupported_grant_type,
        // or insufficient_scope — in which case getRequiredScope() names the scope, or is null without a challenge.
        System.err.println("OAuth " + e.getOAuthError() + " scope=" + e.getRequiredScope());
    }
    // X-Rate-Limit-Limit / -Remaining / -Reset of the failed response, or null when absent.
    System.err.println("Rate limit " + e.getRateLimitRemaining() + "/" + e.getRateLimitLimit()
            + ", resets in " + e.getRateLimitReset() + "s");
    // FreePlanEmailLimit is a daily cap whose Retry-After can be hours away: reschedule instead of sleeping.
    if (e.getStatusCode() == 429 && e.getRetryAfterSeconds() != null && !"FreePlanEmailLimit".equals(e.getCode())) {
        try {
            Thread.sleep(e.getRetryAfterSeconds() * 1000L); // options.maxRetries covers reads only, never uploads
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
        }
    }
} catch (NetworkException e) {
    System.err.println("Network error: " + e.getMessage());
} catch (AssinafyException e) {
    System.err.println("SDK error: " + e.getMessage());
}
```

## Envelopes and embedded signing

Upload and wait for metadata on each PDF before creating an envelope. The signers must already belong to the
workspace. This example uses existing `doc-a`, `doc-b`, and `signer-a` identifiers; replace them with returned IDs.

```java
CreateEnvelopePayload payload = new CreateEnvelopePayload()
    .setName("Service agreement").setMessage("Please sign the agreement and annex.")
    .setReminder("weekly")
    .setMaxTotalCredits(new BigDecimal("2.50"))
    .setSigners(List.of(SignerRef.of("signer-a").setSignAs("Buyer").setVerificationMethod("Email")
        .setNotificationMethods(List.of("Email"))))
    .setDocuments(List.of(
        new EnvelopeDocumentPayload().setId("doc-a").setSignerIds(List.of("signer-a"))
            .setMethod("virtual").setExpiresAt("2026-12-31T23:59:59Z"),
        new EnvelopeDocumentPayload().setId("doc-b").setSignerIds(List.of("signer-a"))));
CostEstimate price = client.envelopes.estimateCost(payload);
if (!Boolean.TRUE.equals(price.getHasSufficientResources())) {
    throw new IllegalStateException(price.getBlockingReason());
}
DocumentEnvelope envelope = client.envelopes.create(payload, "agreement-creation-key");
```

Both pricing and creation take this JSON. Creation additionally sends `Idempotency-Key: agreement-creation-key`.
The key is scoped to the workspace and survives lost responses; never reuse it for a different envelope.
The SDK does not automatically retry a mutation, even when a key is supplied.

```json
{
  "name": "Service agreement",
  "message": "Please sign the agreement and annex.",
  "reminder": "weekly",
  "max_total_credits": 2.50,
  "signers": [{
    "id": "signer-a", "sign_as": "Buyer", "verification_method": "Email", "notification_methods": ["Email"]
  }],
  "documents": [
    {"id": "doc-a", "method": "virtual", "signer_ids": ["signer-a"], "expires_at": "2026-12-31T23:59:59Z"},
    {"id": "doc-b", "signer_ids": ["signer-a"]}
  ]
}
```

The estimate returns the `CostEstimate` fields shown in the assignment examples. Envelope reads/creation/updates
return the following complete shape (the example shows one document; others use the same shape):

```json
{
  "status": 200,
  "message": "",
  "data": {
    "resource": "envelope",
    "id": "envelope-a",
    "name": "Service agreement",
    "message": "Please sign the agreement and annex.",
    "documents": [{
      "id": "doc-a", "position": 1, "name": "agreement.pdf", "status": "pending_signature",
      "artifacts": {"original": "https://api.assinafy.com.br/v1/documents/doc-a/download/original"},
      "signers": [{
        "id": "signer-a", "full_name": "Example Signer", "email": "signer@example.com",
        "whatsapp_phone_number": null, "completed": false, "signed_at": null
      }]
    }],
    "counts": {"pending_signature": 1},
    "signing_urls": [{"signer_id": "signer-a", "url": "https://app.example.com/sign/example", "embedded": false}],
    "created_at": "2026-11-11T12:00:00Z"
  }
}
```

A list returns an array of these objects plus pagination headers. List document artifacts contain only the
thumbnail URL, which may still return 404 while processing. `counts` becomes null if no documents remain.

```java
PaginatedResult<DocumentEnvelope> envelopes = client.envelopes.list(Map.of("status", "open", "page", "1"));
DocumentEnvelope currentEnvelope = client.envelopes.get(envelope.id());
PaginatedResult<DocumentActivity> trail = client.envelopes.activities(envelope.id(), Map.of("page", "1"));
byte[] zip = client.envelopes.download(envelope.id(), "certificated");
client.envelopes.update(envelope.id(), new UpdateEnvelopePayload()
    .setName("Agreement and annex").setMessage(null).setDocumentIds(List.of("doc-b", "doc-a")));
// PATCH body: {"name":"Agreement and annex","message":null,"document_ids":["doc-b","doc-a"]}
```

Activities have the document activity fields plus `document_id` and `document_name`. ZIP downloads support
`original`, `certificated`, `certificate-page`, `pades` and `bundle`; unavailable artifacts return 404.
The following operations send notices or change membership; invoke them only when your workflow requires it.

```java
EnvelopeResend reminder = client.envelopes.resend(envelope.id(), "signer-a");
// No body. data: {"is_sent":true,"envelope_id":"envelope-a","signer_id":"signer-a"}
client.envelopes.addDocument(envelope.id(), new EnvelopeDocumentPayload().setId("doc-c")
    .setSignerIds(List.of("signer-a")).setMaxTotalCredits(new BigDecimal("1.00")));
// Body: {"id":"doc-c","signer_ids":["signer-a"],"max_total_credits":1.00}; returns DocumentEnvelope.
client.envelopes.removeDocument(envelope.id(), "doc-c"); // cancels it; returns DocumentEnvelope
List<EnvelopeCancellation> cancelled = client.envelopes.cancel(envelope.id());
// No body. data: [{"id":"doc-a","status":"rejected_by_user","cancelled":true}]
client.envelopes.delete(envelope.id()); // only once all documents close; data: [], documents remain
```

For collect documents, set `method=collect` and supply the same `CollectAssignmentEntry`/`CollectFieldPlacement`
objects used by assignments. Every placed signer must match `signer_ids`. Envelopes take no steps; certificate
signers sign virtual documents alone on each. Biometric approval and invitation charges are shared across the
envelope; certificates are charged per document signature.

### Embed origins and sessions

Origin administration uses an API key/user session and requires the Embed plan feature. Configure exact origins
once, then set `embedded=true` on `SignerRef` or `TemplateSigner` during creation. `signing_urls[].url` is null
for these signers. Their normal verification and notification methods still apply.

```java
EmbedOrigin origin = client.embed.addOrigin("https://portal.example.com");
// POST body: {"origin":"https://portal.example.com"}
// data: {"id":"origin-a","origin":"https://portal.example.com","created_at":"2026-11-11T12:00:00Z"}
List<EmbedOrigin> origins = client.embed.listOrigins(); // data: [EmbedOrigin]
client.embed.updateOrigin(origin.id(), "https://new-portal.example.com"); // same body/response shape
SignerRef embeddedSigner = SignerRef.of("signer-a").setEmbedded(true)
    .setVerificationMethod("Email").setNotificationMethods(List.of("Email"));
Assignment embeddedAssignment = client.assignments.create("doc-d",
    new CreateAssignmentPayload().setSigners(List.of(embeddedSigner)));
EmbedSession iframe = client.embed.createSession("doc-d", embeddedAssignment.getId(), "signer-a");
// No body. data: {"url":"https://app.assinafy.com.br/embed/<single-use-token>",
//                 "expires_at":"2026-11-11T12:05:00Z"}
```

The credential must belong to an owner or organizer of the workspace; other members get 403. Load
`iframe.url()` once in the registered parent origin within five minutes. Mint a fresh session on reopening.
Keep the URL out of logs and browser storage. In the browser, pass the URL to the
`@assinafy/embed-sdk` npm package, which mounts the iframe, checks message origins and emits these events:

```js
import { create } from "@assinafy/embed-sdk";
const signing = create({ sessionUrl: url }); // url comes from your backend
signing.on("signed", ({ document_id }) => signing.destroy());
signing.on("error", ({ code }) => signing.destroy());
signing.mount("#signing");
```

| Event | Payload |
|---|---|
| `ready` | `document_id`, `signer_id`; repeats when the frame reloads |
| `signed`, `declined` | `document_id`, `signer_id`, `via` (`embed` or `external`), `document_ids?` for an envelope |
| `resize` | `height` |
| `error` | `code`, `message` |

Error codes are `origin_not_allowed`, `session_expired`, `not_embedded`, `document_unavailable`,
`already_signed`, `access_closed` and `handshake_timeout`. For an expired session or a handshake timeout, mint a
new session. Confirm the outcome on your backend through webhooks.

Removing an origin uses `client.embed.deleteOrigin(origin.id())`, returns `data: []`, and removing the last one
disables new sessions.

`embed.exchange(token, parentOrigin)` exists for the hosted embed-page protocol; integrations should load the
URL instead. It sends `POST /embed/sessions/{token}/exchange`, optionally with
`{"parent_origin":"https://portal.example.com"}`, without workspace credentials. Its response is:

```json
{
  "status": 200, "message": "", "data": {
    "signer_access_code": "<signer-credential>", "signer_id": "signer-a", "document_id": "doc-d",
    "verification_method": "Email", "embed_origins": ["https://portal.example.com"]
  }
}
```

The token is spent even on a 409 refusal. Expired/used/unknown tokens return `410 embed_session_invalid`.
Do not retry the exchange; mint a new session through the workspace flow.

## Workspace usage and notification controls

```java
AccountUsage usage = client.accounts.usage();
WorkspaceAccount capabilities = client.accounts.get(Map.of("expand", "signing_features"), null);
NotificationPolicy policy = client.accounts.getNotificationPolicy();
client.accounts.updateNotificationPolicy(new NotificationPolicy()
    .setOwnersReceiveAll(true).setEvents(Map.of("SignerViewed", false)));
PushPreferences push = client.users.getPushPreferences();
client.users.updatePushPreferences(new PushPreferences().setSignerViewed(false));
```

Usage returns:

```json
{
  "plan": "Pro", "documents_renewal_date": "2026-12-01",
  "balances": {
    "documents": {"balance": 100, "limit": 100, "spent": 0},
    "credits": {"balance": 25.50, "limit": null, "spent": 1.25}
  }
}
```

The account expansion returns `signing_features` with boolean `DigitalCertificate`,
`VerificationIdDocumentFaceMatchBasic`, `WhatsappNotification`, `VerificationBypass`, `Teams`, and `Embed`.
The policy update body is `{"owners_receive_all":true,"events":{"SignerViewed":false}}`; the response adds
`editable` and returns every event key. `editable` is never sent back by the SDK. The full response is:

```json
{
  "editable": true, "owners_receive_all": true,
  "events": {
    "DocumentCompleted": true, "SignerDeclined": true, "DocumentCancelled": true,
    "DocumentAboutToExpire": true, "DocumentExpired": true, "DocumentExpirationReset": true,
    "DocumentProcessingFailed": true, "TemplateProcessingFailed": true,
    "SignerWhatsappFailed": true, "SignerEmailFailed": true,
    "ContractRenewalNotice": true, "ContractExpiring": true, "ContractExpired": true, "ContractRenewed": true,
    "SignerViewed": false, "SignerSigned": true, "SignerIdentityReviewRequired": true
  }
}
```

Only workspace owners update policies. An event disabled by policy is suppressed on all channels, except the
identity-review email, which always sends. Personal push/email preferences still apply. These settings and
usage are unavailable to third-party OAuth apps. A partial push update sends `{"SignerViewed":false}`; the
full push response contains:

```json
{
  "SignerViewed": false, "SignerSigned": true, "DocumentCompleted": true, "SignerDeclined": true,
  "DocumentAboutToExpire": true, "DocumentExpired": true, "SignerIdentityReviewRequired": true,
  "SignerWhatsappFailed": true
}
```

## Signer confirmation, closed access, and certified copies

Confirmation and explicit terms acceptance must precede `getSign` and signing. Email/WhatsApp
verification uses the real code entered by the signer; never manufacture codes for live tests.

```java
client.signerSelf.confirmSignerData(documentId, signerAccessCode, new ConfirmSignerDataPayload()
    .setEmail("signer@example.com").setWhatsappPhoneNumber("+5548999990000").setHasAcceptedTerms(true));
// PUT body: {"email":"signer@example.com","whatsapp_phone_number":"+5548999990000","has_accepted_terms":true}
// Success: {"status":200,"message":"","data":[]}; Java returns null.
client.signerSelf.verifyWhatsapp(codeEnteredBySigner, signerAccessCode);
// POST /verify body: {"verification-code":"<entered-code>"}; success data: [], Java null.
AccountTheme signerTheme = client.signerSelf.getTheme(signerAccessCode);
byte[] signerLogo = client.signerSelf.downloadLogo(signerAccessCode);
DocumentDetails signerView = client.signerSelf.getSign(signerAccessCode, null, "envelope", documentId);
DocumentDetails beforeConfirmation = client.signerSelf.getCurrentDocument(signerId, signerAccessCode, "envelope");
```

The theme uses the existing `AccountTheme` fields, including `account_name`; logo returns image bytes.
A closed signer view contains only `id`, `name`, `status`, limited `current_signer`, and these fields:

```json
{
  "is_signer_access_closed": true,
  "certified_copy": {"available": true, "notification_method": "Email", "resends_left": null},
  "envelope": {"id": "envelope-a", "name": "Service agreement"}
}
```

```java
CertifiedCopy copy = client.signerSelf.requestCertifiedCopy(signerAccessCode, documentId);
// Optional body: {"document_id":"doc-a"}; goes to the contact used during signing.
// data: {"available":true,"notification_method":"Email","resends_left":null,"sent_to":"s***@example.com"}
byte[] certified = client.signerSelf.downloadCertifiedCopy(downloadToken, false);
byte[] pades = client.signerSelf.downloadCertifiedCopy(downloadToken, true); // qualified certificates only
CertifiedCopy resent = client.signerSelf.resendCertifiedCopy(expiredDownloadToken); // same response shape
```

Email resends are limited to once per two minutes and ten per day; WhatsApp allows one resend per signature
request. Completion links last seven days; resent links last thirty minutes. Expired download HTML raises
`ApiException`, rather than returning invalid PDF bytes. Signer access codes download only `original`; use the
separate download token for completed PDFs. Workspace credentials are never attached to token requests.

## Webhook overlap and test delivery

```java
WebhookSecretRotation rotation = client.webhooks.rotateEndpointSecret(endpointId, true);
// POST body: {"keep_previous":true}
// data: {"secret":"whsec_<new-key>","previous_secret_expires_at":"2026-11-12T12:00:00Z"}
WebhookVerifier nextVerifier = new WebhookVerifier(rotation.secret());
WebhookDispatch attempt = client.webhooks.testEndpoint(endpointId);
// POST with no body; data is WebhookDispatch with kind="manual", event="webhook_test", duration_ms.
```

During the 24-hour overlap, deliveries contain signatures for both keys, so switch consumers to the new key
before `previousSecretExpiresAt()`. OAuth apps may rotate and test with `webhooks:write`, but cannot retrieve
an existing secret. Test delivery works for paused/inactive endpoints without lifting the pause; it carries
null payload/origin and no secret. Inspect the attempt's delivery result before treating the receiver as ready.

## Scheduled sends and observers

New schedules require an active paid plan or contract. Scheduling stores the create request without sending now. Use whole-second, timezone-qualified
`send_at` between one hour and ninety days from now; expiration must be at least two hours after that.
The server sends due jobs within its five-minute processing interval. Request `documents:write` to manage
sends and include `documents:read` to list them. See the
[complete schemas](API_REFERENCE.md#scheduled-sends-watchers-and-delivery-history).

```java
String sendAt = OffsetDateTime.now(ZoneOffset.UTC).withNano(0).plusDays(1).toString();
CreateAssignmentPayload request = new CreateAssignmentPayload().setMethod("virtual")
    .setSigners(List.of(SignerRef.of(signerId).setSignAs("Witness")
        .setVerificationMethod("Email").setNotificationMethods(List.of("Email"))))
    .setMaxTotalCredits(new BigDecimal("1.25"));
ScheduledSend queued = client.assignments.schedule(documentId, request, sendAt);
PaginatedResult<ScheduledSend> page = client.scheduledSends.list(Map.of("document_id", documentId));
ScheduledSend cancelled = client.scheduledSends.cancel(queued.id());
// To send another pending job now:
ScheduledSend replacement = client.assignments.schedule(documentId, request, sendAt);
ScheduledSend sent = client.scheduledSends.sendNow(replacement.id());
String assignmentId = sent.assignmentId();
List<SignerCapacity> capacities = client.assignments.signerCapacities(documentId);
```

Assignment schedule request and response (`send_at` uses a future date chosen by the caller):

```json
{
  "method": "virtual",
  "signers": [{"id":"signer-id","sign_as":"Witness","verification_method":"Email","notification_methods":["Email"]}],
  "max_total_credits": 1.25,
  "send_at": "2027-01-01T12:00:00Z"
}
```

```json
{
  "status": 200, "message": "", "data": {
    "resource": "scheduled_send", "id": "job-id", "type": "assignment",
    "document_ids": ["document-id"], "status": "pending", "send_at": "2027-01-01T12:00:00Z",
    "assignment_id": null, "envelope_id": null, "failure_reason": null,
    "created_at": "2026-12-31T12:00:00Z", "processed_at": null
  }
}
```

Cancellation and immediate send use an empty body and return the same full model: status becomes `cancelled`
or `sent`, respectively; successful send fills `assignment_id` or `envelope_id` and `processed_at`.
A refused immediate send preserves `pending`; cancelled, processing, sent and failed jobs return 409.
List returns the same objects in `data: [...]`, with `X-Pagination-*` headers. Capacities returns
`data: [{"signer_id":"signer-id","sign_as":"Witness"}]`.

An envelope schedule uses a different ready document and the same contact:

```java
CreateEnvelopePayload envelope = new CreateEnvelopePayload().setName("Agreement package")
    .setSigners(List.of(SignerRef.of(signerId).setVerificationMethod("Email")
        .setNotificationMethods(List.of("Email"))))
    .setDocuments(List.of(new EnvelopeDocumentPayload().setId(otherDocumentId).setMethod("virtual")
        .setSignerIds(List.of(signerId))))
    .setMaxTotalCredits(new BigDecimal("2.50"));
ScheduledSend envelopeJob = client.envelopes.schedule(envelope, sendAt);
ScheduledSend envelopeSent = client.scheduledSends.sendNow(envelopeJob.id());
ResendCostEstimate reminder = client.envelopes.estimateResendCost(envelopeSent.envelopeId(), signerId);
```

```json
{
  "name": "Agreement package",
  "signers": [{"id":"signer-id","verification_method":"Email","notification_methods":["Email"]}],
  "documents": [{"id":"other-document-id","method":"virtual","signer_ids":["signer-id"]}],
  "max_total_credits": 2.50,
  "send_at": "2027-01-01T12:00:00Z"
}
```

The schedule response uses `type: "envelope"` and the envelope's `document_ids`; a successful send fills
`envelope_id`. Scheduling does not read `Idempotency-Key`. Reminder estimates use an empty body and use the
[resend estimate payload](API_REFERENCE.md#response-payload-catalog), sending no notification.

Watchers need API-key/user-session authentication and existing email contacts. Configure them before the
document ends. They receive only its terminal status, without a signing link or file:

```java
List<Signer> watchers = client.documents.setWatchers(documentId, List.of(watcherId));
watchers = client.documents.listWatchers(documentId);
client.documents.setWatchers(documentId, List.of()); // clear
List<SignerNotificationHistory> histories = client.documents.notificationHistory(documentId);
```

Watchers request `{"watcher_ids":["watcher-id"]}` and return `data: [Signer]`, using the complete contact
payload in [Signers](#signers); clearing returns `data: []`. Notification history returns signer IDs and
complete delivery entries, including nullable `delivered_at` and `opened_at`, as shown in the
[delivery history schema](API_REFERENCE.md#delivery-history-and-envelope-reminders). Opening is a delivery hint,
not evidence of the signer reading or signing the document.

## OAuth environment resource identifiers

Use metadata from your configured API environment and the authorization endpoint from its trusted issuer's
discovery document. An environment's canonical resource may differ from the hostname used for API requests.
Persist the chosen resource alongside state and verifier so the callback uses the exact same value.

```java
OAuthProtectedResource metadata = client.oauth.protectedResourceMetadata();
String resource = metadata.getResource();
String authorizeUrl = client.oauth.authorizationUrl(new OAuthAuthorizationRequest(clientId, redirectUri)
    .setAuthorizationEndpoint(trustedAuthorizationEndpoint)
    .setResource(resource).setScopes(List.of("documents:read", "documents:write", "offline_access"))
    .setState(state).setCodeVerifier(verifier));
// After validating callback state and issuer:
OAuthTokens tokens = client.oauth.exchangeAuthorizationCode(
    clientId, clientSecret, code, redirectUri, verifier, resource);
```

The authorization URL and token form both send `resource=<canonical-resource>`. Production uses resource
`https://api.assinafy.com.br` and issuer `https://auth.assinafy.com.br`; validate the callback against that issuer.
The token response and refresh/revocation rules remain those in the OAuth section above.
