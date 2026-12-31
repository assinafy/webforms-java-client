# Changelog

## [Unreleased]

## [2.21.0] - 2026-12-31

### Added
- `users.getSelf()` returns the user's workspaces in `User.getAccounts()`.

### Fixed
- Webhook endpoints and subscriptions accept an empty event list, which keeps the registration and stops its
  deliveries.
- Webhook URLs with underscores in the host or unencoded characters in the path or query are accepted when
  creating, updating, finding and deleting endpoints.

### Changed
- The API reference covers the limits on tag names, embed sessions, OAuth connections and stored webhook
  responses, the role that can create embed sessions, and assignment items whose signer was deleted.

## [2.20.0] - 2026-12-29

### Added
- Hide signers, and how many there are, from each other on assignments, scheduled sends, envelopes and
  template documents. `Assignment` returns both settings.
- Rename a collect field or change whether it is required for a single document through
  `CollectFieldPlacement`. `AssignmentItem.getFieldName()` returns the name used.
- Pass an idempotency key when creating accounts, documents, signers, fields, tags and teams to recover the
  record after a lost response.
- Set or clear the workspace colors with `AccountPayload.setPrimaryColor` and `setSecondaryColor`.
- Replace signing links already sent when changing a signer's contact with
  `UpdateSignerPayload.setCancelPreviousLinks`.
- Sort webhook delivery history with `ListDispatchesParams.setSort`.

### Fixed
- Template cost estimates send each signer's `step` and `embedded` settings.
- Collect cost estimates no longer require `entries`.
- Idempotency keys that are blank or have surrounding spaces are refused instead of being dropped or trimmed.
- Tag names are measured after repeated spaces collapse.

### Changed
- `CollectFieldPlacement` has two more record components. Its existing constructors remain; record patterns that
  deconstruct it need the new components.
- `contracts.renew(documentId)` is deprecated because a renewal needs `term` or `end_date`.
- The API reference lists refusal codes with the action to take, contract field codes and complete
  status codes per operation.
- Build with Maven Wrapper 3.4.0, Maven Source Plugin 3.5.0 and Maven Enforcer Plugin 3.8.0.

## [2.19.0] - 2026-12-24

### Added
- Recover an assignment by passing a document-scoped idempotency key to `assignments.create`.
- Require a saved signature image for virtual signing on assignments, envelopes, template documents
  and the upload helper. Scheduled sends preserve the setting.
- Read document details, the original PDF, thumbnails and page images with a signer access code.
  Filter and paginate compact signer searches with signer or workspace credentials.
- Read and update `SignerEmailFailed` to receive email delivery failure alerts.

### Fixed
- Keep the required OAuth scope when both the response body and the authentication challenge
  report `insufficient_scope`.

### Changed
- Update Okio to 3.19.0.

## [2.18.0] - 2026-12-22

### Added
- Include approvers in assignment estimates, immediate invitations and scheduled sends. Read a verified
  participant’s workflow and record an approval without signing.
- Enable one-time signer handoffs on assignments and envelopes. Preview the pending documents and
  invitation cost before replacing a signer with a workspace contact.

## [2.17.0] - 2026-12-18

### Added
- Read and set the workspace retention period, inspect or keep a document, and list and restore hidden
  documents. Hash verification now exposes the erasure timestamp.
- Read whether a signer can open each listed document and whether a search result awaits certification.
- Read and update the two email preferences for monthly Free plan document limits.

## [2.16.0] - 2026-12-17

### Added
- Move templates between teams, read their team IDs and get template counts from bulk moves.
- Read and update the workspace MFA requirement.
- Get the stored MIME type, file version and update time with `accounts.uploadLogoWithMetadata`.
- Require scrolling for immediate or scheduled assignments and submit a scroll declaration when signing
  one or several documents.
- Set signing capacities on envelope signers, template roles and collect fields for a contact in two capacities.

### Fixed
- Preserve signer IDs, steps and embedding in assignment estimates so one contact signing in two
  capacities is priced once.
- Reject OAuth refresh responses that omit the access token even when the refresh token rotates.

### Changed
- Update Jackson Core and Databind to 2.21.10.

## [2.15.0] - 2026-12-14

### Added
- Create and update choice fields with ordered options and menu or radio display. Read the options on
  field definitions and assignment items.
- Request tag usage and document, template and template-default counts on workspace and document tag routes.
- Read the optional resource discriminator on teams and workspace identities. Existing constructors remain available.

### Fixed
- Create collect assignments from placed fields without repeating the signers. Estimates and scheduled
  assignments still require explicit signers.
- Submit a null value for an optional collect item with `AssignmentSignEntry`.

## [2.14.0] - 2026-12-12

### Added
- Manage teams, membership, visibility and access for existing credentials through `client.teams`.
- File uploaded and template-generated documents under a team and read team IDs on documents and envelopes.
- Read or update the workspace identity and read subscription type and features.
- Select the signer's language with `signerSelf.setLanguage` and request localized API messages with
  `AssinafyClientOptions.setAcceptLanguage`. User and signer responses expose `language`.

### Fixed
- `uploadAndRequestSignatures` limits failure cleanup to unassigned uploads, preserving a document when
  assignment creation succeeds but its response is lost.
- Assignment, template and envelope requests reject incompatible verification and notification methods
  before sending. Envelope creation checks signer membership and certificate restrictions per document.
  Envelope creation and document additions reject negative credit ceilings.

## [2.13.0] - 2026-12-08

### Added
- `signerSelf.stopReminders` stops automatic reminders for the signer's request while leaving manual reminders
  and deadline notices enabled.
- Assignment and envelope creation and scheduling support `daily` or `weekly` automatic email reminders.
- `documents.delete(documentId, true)` atomically deletes only an unassigned document.
- Signer document search accepts the `envelope_id` filter with signer or workspace credentials.

### Fixed
- Assignment creation sends copy-recipient IDs under the API's `copy_receiver_ids` field.
- Workspace signer-document helpers reject signer access codes supplied through query maps.

## [2.12.1] - 2026-12-02

### Fixed
- `signers.findByEmail` requests the signers endpoint's documented maximum of 50 records per page while
  preserving its full pagination scan.

## [2.12.0] - 2026-11-30

### Added
- `documents.cancel` cancels a document out for signature or held for identity review and keeps it, its files
  and its history.
- Document upload accepts Word (`.doc`, `.docx`) and OpenDocument (`.odt`) files, which the API converts to PDF.
- `ApiException.getErrors()` lists the field-level refusals of a response as `FieldError` records.
- `ScheduledSend.nextAttemptAt()` reports when a send held back by the daily signer email limit is retried.

### Fixed
- `assignments.whatsappNotifications` reads the ISO 8601 `sent_at` the API returns; `getSentAt()` still returns
  Unix seconds.
- `WebhookVerifier` accepts events whose `payload` is an empty array, and response objects the API sends as `[]`
  read as null.
- `documents.waitUntilReady` returns for documents in `pending_identity_review` or `certificating`.
- `assignments.sign` sends the empty array a virtual assignment takes.
- OAuth token, revoke and protected-resource metadata requests carry no workspace API key or bearer token.
- `oauth.exchangeAuthorizationCode` rejects a token response without an access token.
- Authorization URLs default to the authorization server of the configured API environment.
- An HTTPS base URL whose host starts with `127.` no longer allows cleartext connections.
- Envelope creation rejects `sign_as` and per-document credit ceilings, and envelope renames are validated.

### Deprecated
- `ConfirmSignerDataPayload.setFullName` and `setGovernmentId`: the API ignores them; update the contact with
  `signers.update`.
- `signerSelf.downloadDocument(signerId, documentId, artifactName)` without a signer access code.

### Removed
- `client.auth` and its models (`AuthenticationResult`, `MfaMethods`, `TotpEnrollment`, `SocialLoginPayload`,
  `EmailResponse`, `ApiKeyResponse`): login, two-factor login and enrollment, social login, password reset and
  change, and API-key management. Integrations authenticate with an API key or an OAuth application.

### Changed
- Every client shares one connection pool and dispatcher.
- Jackson 2.21.9 on the 2.21 LTS line.

## [2.11.0] - 2026-11-24

### Added
- Scheduled assignment and envelope creation, with workspace listing, cancellation and immediate sending.
- Document watchers, signer capacities, notification history and envelope reminder cost estimates.
- Assignment signer `sign_as` and notification delivery/open timestamps.
- `ApiException.getCode()` exposes machine-readable API refusal codes.
- OAuth code exchange accepts the canonical resource identifier published by environment metadata.

### Fixed
- OAuth authorization endpoint overrides reject insecure URLs, credentials, queries and fragments.
- TOTP enrollment descriptions redact the secret and provisioning URL.

### Changed
- Jackson uses the supported 2.21 LTS line, with patch updates restricted to that line.
- Maven Help Plugin and the pinned Java setup action are updated.

## [2.10.0] - 2026-11-11

### Added
- `client.envelopes` supports multi-document signing, cost estimates, progress, updates, downloads,
  cancellation, reminders, and document membership with typed payloads and responses.
- `client.embed` supports allowed origins and single-use hosted signing sessions; assignment and template
  signers accept `embedded`.
- Assignment, template, and envelope creation support credit ceilings. Template and envelope creation
  accept idempotency keys without enabling automatic retries.
- Account usage, signing capabilities, workspace notification policies, and personal push preferences.
- Signer branding, closed-access state, certified-copy requests and bearer-token downloads.
- Webhook test deliveries and secret rotation with optional 24-hour overlap, including OAuth rotation.
- Envelope expansions, signed page renders, paginated document activities, delivery duration, and
  certification timestamps are exposed by the client.

### Fixed
- Successful OTP verification and signer confirmation accept empty response arrays while preserving legacy
  object responses. Signer confirmation supports WhatsApp contacts and explicit terms acceptance.
- Certificate cost estimates no longer apply signing-step rules to channel-only payloads. Template role
  validation lets the API distinguish signing roles from copy receivers.
- Bearer-authenticated requests keep workspace credentials withheld across redirects and root API URLs.
- Binary downloads reject expired-link HTML instead of returning it as artifact bytes.

### Changed
- Portuguese and English quickstarts cover the signing, envelope, embedded, webhook, and OAuth flows;
  complete request and response catalogs remain in the reference and examples.

## [2.9.1] - 2026-11-02

### Fixed
- Signer updates can clear `email` with an empty string while Java `null` continues to omit the property.
- New or changed webhook endpoint URLs require HTTPS; exact lookup and deletion still accept stored legacy
  HTTP URLs.

## [2.9.0] - 2026-10-28

### Added
- `client.contracts` covers contract listing, terms and amendment reads/writes, related instruments, renewal,
  and termination with typed request and response models.
- Template document creation can find or create a signer from `email`, `name`, and
  `whatsapp_phone_number` when no signer ID is supplied.
- Contract notification preferences, document verification links, workspace plan limits, assignment document
  and creation fields, and webhook pause/retry state are available on their response models.
- Document activities accept `sort`, and webhook endpoints can be filtered by their exact registered URL.

### Fixed
- Digital-certificate signers are allowed in template workflows without placed signer fields and are rejected
  before HTTP when they share a signing step with another signer.

### Changed
- OkHttp is updated to 5.5.1 and Jackson to 2.22.4; the compiler, test, install, and deploy plugins use their
  latest Maven 3-compatible releases.

## [2.8.1] - 2026-10-19

### Fixed
- `assignments.create` and `assignments.estimateCost` reject `DigitalCertificate` signers unless the assignment
  method is `virtual`, before an unusable `collect` request can invite signers or consume credits. Template
  creation and estimation reject certificate signers until the API enforces the rule after deriving the method
  from placed fields. All paths expose the stable `digital_certificate_requires_virtual_method` validation
  code through `ValidationException.getErrors()`.

## [2.8.0] - 2026-10-16

### Added
- Biometric identity verification: signer status and consent-based session creation, account review,
  evidence-image downloads, and approval or rejection through typed response models.
- `Signer.getIdentityVerificationStatus()` exposes the assignment's biometric state.
- `webhooks.deleteEndpointByUrl(url[, accountId])` deletes an endpoint using its exact registered URL.

### Fixed
- `WebhookEndpoint.secret()` preserves the signing secret returned once on endpoint creation, including
  for OAuth applications. The existing nine-argument constructor remains available; record patterns must
  include the new `secret` component.

### Security
- Webhook timestamp checks reject extreme values without integer overflow.
- Capture bearer URLs and webhook creation secrets are redacted from their response models' `toString()`.

## [2.7.3] - 2026-10-12

### Added
- `documents.sendTokenByEmail(documentId, recipient)` returns the endpoint's `data` as `SendTokenResult`
  (`document`, `channel`, `recipient`). `sendToken` keeps its `void` signature and delegates to it.
- `ApiException.getRateLimitLimit()`, `getRateLimitRemaining()`, and `getRateLimitReset()` expose the
  `X-Rate-Limit-*` headers of a failed response; on HTTP 429, `getRetryAfterSeconds()` carries `Retry-After`.
- Explicit workspace-credential methods for routes that also accept a signer access code:
  `signerSelf.listDocumentsAsWorkspace`, `signerSelf.searchDocumentsAsWorkspace`, `fields.validateAsWorkspace`,
  and `fields.validateMultipleAsWorkspace`.
- `TemplateListItem.getDefaultDocumentTags()` maps the list response's `default_document_tags`.

### Changed
- `fields.validate(fieldId, value, signerAccessCode[, accountId])` and
  `fields.validateMultiple(values, signerAccessCode[, accountId])` now require a non-blank access code. Passing
  `null` used to fall back to workspace credentials; call `validateAsWorkspace` / `validateMultipleAsWorkspace`
  for that instead.
- `fields.validate(fieldId, value)` and `fields.validateMultiple(values)` are deprecated in favour of the
  `...AsWorkspace` methods; they keep working.
- Cost estimates send only what the API prices: `assignments.estimateCost` sends each signer as
  `{verification_method, notification_methods}`, and `documents.estimateCostFromTemplate` sends
  `{role_id, verification_method, notification_methods}`. Signer IDs and steps stay on creation requests.

### Fixed
- `documents.sendToken` and `sendTokenByEmail` expect the signer's email address as the recipient.
- Signer decline reasons longer than 2000 characters fail fast in `assignments.decline` and
  `signerSelf.declineMultiple`.
- `auth.socialLogin` and `auth.linkSocialLogin` accept `google`, the only provider the API supports.

### Security
- A request carrying a `signer-access-code` is authenticated by that code alone: the client no longer attaches
  its API key or bearer token to signer-facing requests.

## [2.7.2] - 2026-10-11

### Added
- `com.assinafy.sdk.models.Patterns` exposes the email validation pattern shared by request models and resources.

### Fixed
- `documents.sendToken` validates `channel` as `email` before sending; the API rejects every other channel with
  HTTP 400, so invalid channels now fail fast with a `ValidationException`.
- Plain-HTTP connections are accepted only for loopback base URLs (local test servers); a redirect away from
  HTTPS can no longer downgrade a request to cleartext against a remote host.
- A binary endpoint answering with JSON under HTTP 200 now raises `ApiException` instead of `NetworkException`;
  both extend `AssinafyException`, and the new type matches how every other protocol error surfaces.
- `AssinafyClient.fromConfig` treats an alias explicitly mapped to `null` as absent and falls through to the
  next alias (`api_key`/`apiKey`, `token`/`access_token`/`accessToken`, `base_url`/`baseUrl`).

### Security
- Credential headers remain attached only on same-origin requests, and TLS 1.2+ is now the only transport
  option for non-loopback base URLs.

## [2.7.1] - 2026-10-11

### Added
- Published to Maven Central as `com.assinafy:webforms-java-client-sdk`. Installing no longer needs a
  repository entry or a GitHub token; GitHub Packages keeps receiving the same versions.

## [2.7.0] - 2026-10-07

### Added
- Webhook endpoints: an account can register one endpoint, or up to three on paid plans.
  `webhooks.listEndpoints`, `createEndpoint`, `getEndpoint`, `updateEndpoint`, and `deleteEndpoint` manage
  them with `WebhookEndpointPayload` and `WebhookEndpoint`.
- Signed webhook deliveries: `webhooks.getEndpointSecret` and `rotateEndpointSecret` return an endpoint's
  Standard Webhooks secret, and `WebhookVerifier` checks a delivery's `webhook-signature` and
  `webhook-timestamp` and parses its body into `WebhookEvent`.
- `ListDispatchesParams.setEndpointId` filters delivery history by endpoint; `WebhookDispatch.getEndpointId`
  names the endpoint a delivery went to.
- Two-factor authentication: `auth.verifyMfa` completes a login whose result carries
  `AuthenticationResult.getMfaToken()`, and `auth.listMfaMethods`, `startTotpEnrollment`,
  `confirmTotpEnrollment`, `regenerateRecoveryCodes`, and `removeMfaMethod` manage authenticator-app
  enrollment. `User.getMfaEnabled()` exposes `is_mfa_enabled`.
- `CreateSignerPayload.setGovernmentId` sends the signer's CPF on creation.

### Changed
- The webhook subscription operations (`register`, `getSubscription`, `inactivate`) act on the account's oldest
  webhook endpoint.

## [2.6.2] - 2026-10-05

### Changed
- Live sandbox tests run locally; GitHub Actions runs the mock-backed verification and release builds.

## [2.6.1] - 2026-10-05

### Fixed
- Mutating requests are sent once, including uploads, signatures, updates, and deletes. Redirects and
  automatic HTTP 408/503 replay no longer repeat a request that can produce side effects.
- OAuth authorization rejects malformed HTTPS callbacks, callbacks containing user information or fragments,
  and invalid individual scope tokens before sending a request.

### Added
- `OAuthTokens.getIssuedTokenType()` exposes the optional `issued_token_type` response field.

### Documentation
- Resource overloads include their HTTP method and path in Javadoc.
- OAuth examples include refresh, revocation, userinfo, and protected-resource request/response payloads.

## [2.6.0] - 2026-09-25

### Fixed
- OAuth token and revoke requests are sent as `application/x-www-form-urlencoded`, as the OAuth guide
  specifies, instead of JSON.
- `client.oauth` sends each token and revoke request once. OkHttp no longer re-sends one on its own — after a
  connection failure, a `408`, a `503` with `Retry-After: 0`, or a redirect, which `client.oauth` no longer
  follows — because a re-sent refresh replays a refresh token the first attempt may already have retired, which
  ends the user's connection. A dropped call now raises `NetworkException`, and such a response `ApiException`
  with its status.
- `refreshToken(...)` throws `ValidationException` when a successful response carries no new refresh token —
  missing, blank, or the one sent — instead of returning a token set with nothing safe to store. Migration:
  handle it like `invalid_grant` and ask the user to reconnect.
- `authorizationUrl(...)` rejects a `setResource(...)` value other than the client's API origin, the value
  `exchangeAuthorizationCode(...)` sends; a mismatch always failed at the token endpoint with `invalid_target`.
- Docs: a refresh token is valid for 30 days and every refresh returns a new one with a fresh 30 days; a
  connection only expires after 30 days without a refresh.
- Docs: after a refresh, the examples call the API through a client built with the renewed access token and
  revoke the most recently saved refresh token. Never re-send a refresh token after a failure that may have
  reached the server: re-read storage, continue only if it holds a newer token, and otherwise ask the user to
  reconnect. Only a DNS failure, a refused connection, or a failed TLS handshake is safe to retry.

### Added
- `DocumentVerification.getAgreementCode()` exposes `agreement_code`, the agreement code printed on the
  document certificate.

## [2.5.1] - 2026-09-25

### Security
- The SDK's own HTTPS client now requires TLS 1.2 or newer; TLS 1.0 and 1.1 are refused. Clients supplied by the caller are unchanged.

## [2.5.0] - 2026-09-23

### Added
- OAuth authorization requests can include `webhooks:write` to configure and deactivate a workspace webhook subscription.

## [2.4.0] - 2026-09-21

### Fixed
- Require at least one signer on every assignment body and always send the `signers` key. The
  published contract marks `signers` as required only for `virtual`, but the API prices per signer
  in both modes and answers a signer-less body with
  `400 "Pelo menos um signatários precisa ser informado."` `buildPayload` carved out collect
  estimates and then omitted the key entirely, so such an estimate could never be priced.
- Drop the `collectEstimateWithoutSigners` live test. It caught that 400 and treated it as "not
  deployed to this environment", which is what kept the contract misreading alive.

## [2.3.0] - 2026-09-20

### Added
- `client.oauth` covers the OAuth 2.1 authorization-code flow the API now publishes, for applications acting in
  other people's workspaces with those users' permission: `exchangeAuthorizationCode(...)`,
  `refreshToken(...)`, `revoke(...)`, `userInfo()`, and `protectedResourceMetadata()`. An access token is used
  like any other bearer credential, through `AssinafyClientOptions.setToken(...)`.
- `oauth.authorizationUrl(OAuthAuthorizationRequest)` builds the browser-facing authorization URL. It fixes
  `response_type=code` and `code_challenge_method=S256`, derives the PKCE challenge from the verifier so the
  two cannot disagree, and defaults the RFC 8707 resource indicator to the origin of the client's base URL.
  `OAuthResource.generateCodeVerifier()` and `generateState()` produce the per-attempt secrets from
  `SecureRandom`.
- `OAuthTokens`, `OAuthUserInfo`, and `OAuthProtectedResource` model the three flat responses those endpoints
  return. RFC 6749, OpenID Connect, and RFC 8615 each require a bare object, so they are not wrapped in the
  platform's `{status,message,data}` envelope and the SDK reads them directly.
- `ApiException.getOAuthError()` carries the RFC 6749 error code of a failure — `invalid_grant`,
  `invalid_client`, `invalid_target`, `unsupported_grant_type`, `insufficient_scope` — read from a flat
  `{error, error_description}` body or from a `WWW-Authenticate` challenge. On an `insufficient_scope`
  rejection, `getRequiredScope()` names the scope to reconnect with, which is the difference between a
  permission the user has not granted and a workspace the token cannot reach.

### Changed
- An error body that carries `error_description` instead of `message` surfaces that text as the exception
  message, rather than the generic `API request failed with status N` that discarded the server's explanation.
- Redirect URIs and PKCE code verifiers are validated before a request is sent: a non-HTTPS or fragment-bearing
  redirect URI, and a verifier outside the RFC 7636 grammar of 43 to 128 unreserved characters, raise
  `ValidationException` locally rather than costing a round trip and an `invalid_grant`.

### Documentation
- `README.md` is the complete integration guide in Portuguese, following one document from installation to a
  signed, downloaded PDF, and `README.en.md` is the same guide in English. Both gain an OAuth stage, the
  verification and notification method tables with their coupling rules and per-signer costs, the ICP-Brasil
  A1/A3 certificate requirements, the document artifact table, and the environment table.
- `docs/API_REFERENCE.md` covers the four new operations, the OAuth request and response payloads, the scope
  catalog, and the flow's client-side rules; `docs/EXAMPLES.md` adds a six-step runnable OAuth walkthrough.

### Test Suite
- 237 mock-backed unit tests + 36 live sandbox tests, green on JDK 25. Sixteen new tests pin the OAuth request
  bodies, the flat response parsing, the S256 authorization URL, the two error-code sources, and the
  host-root metadata path. The two new live tests skip while OAuth remains undeployed to the sandbox.

## [2.2.0] - 2026-09-02

### Added
- `User.getPasswordSet()` / `setPasswordSet(Boolean)` expose the `is_password_set` property that
  `GET /users/self` returns. It is `false` for an account that can only sign in through a social provider, so
  a caller can tell whether the email/password and change-password routes apply before offering them.
- `BaseResource` gains three `protected` helpers for subclasses and resources: `orEmpty(List)` normalizes an
  array endpoint's `"data": null` to an empty list, and `signerAccessCodeQuery(String)` /
  `optionalSignerAccessCodeQuery(String)` build the `signer-access-code` query map, with the required variant
  rejecting a blank code. The parameter name is available as the `SIGNER_ACCESS_CODE` constant.

### Changed
- `DocumentActivity.getPayload()` documents that its value is a JSON object for most events but a JSON array
  for others, such as `document_prepared`. It stays typed as `Object` for that reason; deserializing it as a
  map fails on the array form and takes the whole `documents.activities(...)` call with it.
  `getOrigin()` documents its `ip` and `user-agent` keys and that it is null for server-generated events.
- Every list-returning method builds its non-null result through the shared `orEmpty(...)`, replacing twelve
  copies of the same null check and the two different empty-list idioms they used.
- `signerSelf`, `assignments`, and `fields` build the `signer-access-code` query through the shared
  `BaseResource` helpers instead of three private variants of the same code.

### Documentation
- `docs/API_REFERENCE.md` records `is_password_set` on `User`, the two `DocumentActivity` payload shapes, and
  the two digital-certificate routes the API deploys without publishing a schema for, which is why the SDK
  does not wrap them.
- `README.md` and the POM describe what this client wraps as the Assinafy API, which is what the API calls
  itself; there is no separately named "Assinafy Webforms API". The `webforms` in the artifact name is
  historical and the README says so.
- `README.md` documents setter-style client configuration and installation guidance for Java integrations.
- `README.md` adds the release-profile command that gates Javadoc separately from `verify`.

### Test Suite
- 221 mock-backed unit tests + 34 live sandbox tests, green on JDK 25. A new test pins both
  `DocumentActivity` payload shapes.
- `LiveSmokeTest.templateDocumentRoundTrip` treats a workspace with no template as an unmet precondition and
  skips, matching every other environment check in the suite. The API publishes no template-creation route, so
  a workspace without one cannot reach this flow at all.

## [2.1.0] - 2026-08-27

### Changed
- **`signers.create(...)` now always sends the creation request.** Creating a signer whose email already exists raises
  `ApiException`. Call `signers.findOrCreate(payload[, accountId])` to reuse a matching signer;
  `uploadAndRequestSignatures(...)` uses it internally, so that workflow is unchanged.
- `DocumentStatsRow` exposes the full KPI set returned by the stats endpoints: notification counts
  (`email`, `whatsapp`, `bypass`), verification counts (`email`, `whatsapp`, `bypass`,
  `digital_certificate`), viewed, completed, and certified. `getSignatureRequestsEmail()` and
  `getSignatureRequestsWhatsapp()` remain as short accessors for the notification counters.
- `ResendCostEstimate` extends `CostEstimate`, so a resend estimate exposes the complete cost breakdown and
  balances alongside its `total` and `has_sufficient_credits` accessors.
- `documents.replaceTags(...)` and `documents.appendTags(...)` document that the API accepts tag IDs.
- `BaseResource.normalizeBaseUrl(String)` is the single base-URL rule, used by both `AssinafyClient` and every
  resource.
- `UploadAndRequestSignaturesResult.getSignerIds()` returns an unmodifiable copy of the supplied list.
- Removed `protected` transport overloads from `BaseResource` that had no callers (`httpPostBinary`, the
  `Class`-typed and query-parameter `httpDelete` variants, the no-query `httpGetList`, and the no-query
  `httpPutVoid`). Only a third-party subclass of `BaseResource` could reference them.

### Added
- `signers.findOrCreate(payload[, accountId])` — searches by exact case-insensitive email, creates only when
  absent, and recovers from a duplicate-email response caused by a concurrent creator.

### Fixed
- `documents.isFullySigned(...)` and `documents.getSigningProgress(...)` no longer throw
  `NullPointerException` when the API answers with a `"data": null` envelope; they report "not signed" and an
  empty progress instead. `documents.waitUntilReady(...)` keeps polling in the same case.
- `signers.update(...)` and `signers.findByEmail(...)` reject a malformed email with a message naming the
  field, and `signers.findByEmail(...)` now walks every page the API reports rather than only the first 100
  results.
- `signerSelf.verifyEmail(...)` accepts verification codes containing characters outside the URL-safe path
  set; the code travels in the request body, so the path-segment rule did not apply.
- `fields.validateMultiple(...)` rejects an entry with a missing `field_id` before the request is sent.
- `documents.sendToken(...)` rejects a `channel` other than `email` or `whatsapp` before the request is sent.
  The endpoint requires `{recipient, channel}`; an `{email}` body is answered with HTTP 400.
- `uploadAndRequestSignatures(...)` deletes the uploaded document when a later stage fails, attaching any
  cleanup failure to the original exception as a suppressed exception.
- `AssinafyClientOptions.maxRetries` rejects a negative value instead of silently treating it as zero.

### Tooling
- Added the `sandbox-live` GitHub Actions workflow (manual dispatch, `sandbox` environment), and scoped CI `push` builds to the default branch and version tags so a pull
  request builds once.
- Reproducible-build timestamp updated to the release date.

### Test Suite
- 220 mock-backed unit tests + 34 live smoke tests (skipped without credentials), green on JDK 25.

## [2.0.2] - 2026-08-20

### Fixed
- `documents.waitUntilReady(...)` no longer sleeps past its deadline: the final wait is clamped to the time
  remaining, so the method returns or times out within `maxWaitMs`.

## [2.0.1] - 2026-08-20

### Added
- **Account endpoints** (`client.accounts`): list, create, get, update, delete, theme, logo download/upload/
  delete, and account document KPIs.
- **User endpoints** (`client.users`): authenticated profile, notification preferences (get and merge-update),
  and cross-account document KPIs.
- **Typed assignment building**: `CollectAssignmentEntry`, `CollectFieldPlacement`, `DisplaySettings`,
  `AssignmentSignEntry`, and `TemplateEditorField` replace hand-built maps for collect assignments,
  item signing, and template editor fields.
- `AccountPayload`, `AccountTheme`, `DocumentStatsRow`, and `NotificationPreferences` models.
- `docs/API_REFERENCE.md`: the SDK-to-endpoint map, request payload catalog, and response field catalog.

### Changed
- **Java 25 is the bytecode baseline** (was Java 21); the build enforces JDK 25 or newer.
- **OkHttp 4.12.0 → 5.5.0** via the `okhttp-jvm` artifact, with an explicit `okio-jvm` dependency; Jackson
  2.22.2, JUnit Jupiter 6.1.3.
- Every Maven plugin is version-pinned, and the release profile fails the build on any Javadoc warning.

## [2.0.0] - 2026-07-19

This is a **breaking** release: several methods that returned untyped `Map<String, Object>` now return typed
models, one method that targeted a non-existent route was removed, and a signer-facing payload's field names
were corrected.

### Breaking
- **Typed returns replace raw `Map<String, Object>`** (the SDK is now uniformly typed):
  - `assignments.estimateCost(...)` → `CostEstimate` (was `Map`).
  - `documents.estimateCostFromTemplate(...)` → `CostEstimate` (was `Map`).
  - `assignments.estimateResendCost(...)` → `ResendCostEstimate` (was `Map`) with `total`, `breakdown`,
    `credit_balance`, and `has_sufficient_credits` fields.
  - `assignments.resendNotification(...)` → `ResendResult` (was `Map`).
  - `documents.verify(...)` → `DocumentVerification` (was `Map`).
- **`tags.delete(...)`, `documents.detachTag(...)`, and `documents.sendToken(...)` now return `void`** (were
  `Map<String, Object>`). The server response carried only a boolean/echo already asserted by the envelope path.
- **Removed `webhooks.deleteSubscription()`.** It targeted `DELETE /accounts/{id}/webhooks/subscriptions`, a
  route the API does not define. Use `webhooks.inactivate()` (`PUT .../inactivate`) to stop deliveries — there
  is no hard-delete server-side.
- **`signerSelf.confirmSignerData(...)` now returns the updated `Signer`** (was `void`), and
  **`ConfirmSignerDataPayload` fields are corrected** to the endpoint's real schema: `full_name`, `email`,
  `government_id` (removed `whatsapp_phone_number` and `has_accepted_terms`, which the endpoint ignores).
- **`WebhookSubscription` no longer exposes `getId()`/`getCreatedAt()`** — the API models the subscription as a
  singleton per account and returns neither field (both getters always returned `null`).

### Fixed
- **`signerSelf.acceptTerms(...)` and `signerSelf.verifyEmail(...)` now send the `signer-access-code` as the
  required query parameter** instead of in the JSON body. Per the API's security scheme the code is a query
  parameter, so body placement fails authentication. `verifyEmail` sends
  only `{"verification-code": ...}` in the body; `acceptTerms` sends no body.
- **`fields.validateMultiple(...)` now serializes a `null` value** as `{"field_id": ..., "value": null}`
  instead of dropping the `value` key (`@JsonInclude(NON_NULL)` was removed from `FieldValidationPayload`). The
  API requires the key to be present, so both validation methods send an explicit `null` value.
- **The void and binary transport paths now surface an error envelope returned under HTTP 200.**
  `executeVoid`/`executeBinary` inspect the envelope status (as the typed path already did), so a
  `{"status": 4xx, ...}` body under HTTP 200 on a delete/download raises `ApiException` instead of being
  swallowed (or returned as if it were the artifact).
- **`ApiException.getRetryAfterSeconds()` is only populated on retryable statuses (429/503).** Permanent 400/401
  failures carry no retry hint, even when `X-Rate-Limit-Reset` is present.

### Added
- **New endpoint coverage:**
  - `documents.rename(documentId, name)` → `PATCH /documents/{id}` (and a new `httpPatch` transport helper).
  - `documents.search(params[, accountId])` → `GET /accounts/{id}/documents/search` (lightweight search).
  - `assignments.list([params][, accountId])` → `GET /assignments` (sends the account context as the camelCase
    `accountId` query parameter, as the API requires).
  - `signerSelf.searchDocuments(signerId, signerAccessCode, term)` → `GET /signers/{id}/documents/search`.
  - `auth.linkSocialLogin(provider, token)` → `POST /auth/link-social-login`.
  - `webhooks.update(...)` — discoverability alias for `register(...)` (the spec names the PUT "Update").
- `Signer.getSignatureReusable()` (`is_signature_reusable` from `GET /signers/self`), and an
  `uploadSignature(..., Boolean reuse)` overload that sets the `reuse` query parameter.
- New typed models: `CostEstimate`, `CostEstimateBreakdownItem`, `DocumentVerification`, `ResendCostEstimate`,
  `ResendResult`.

### Tooling
- Dependency bumps (patch): Jackson Databind 2.22.0 → 2.22.1, JUnit Jupiter 6.1.0 → 6.1.2. AssertJ (3.27.7),
  and the compiler/surefire plugins are kept on their latest **stable** releases (the newer 4.0.0-M1 /
  4.0.0-beta / 3.6.0-M1 artifacts are pre-releases). OkHttp remains on 4.12.0 — 5.x publishes as a
  Kotlin-Multiplatform artifact and requires switching to `okhttp-jvm` plus MockWebServer API changes; tracked
  separately.
- GitHub Actions bumped and re-pinned to commit SHAs: `actions/checkout` v6.0.3 → **v7.0.0**,
  `actions/setup-java` v5.2.0 → **v5.6.0** (in both `ci.yml` and `release.yml`). Least-privilege permissions,
  the JDK 21 + 25 matrix, and concurrency are unchanged.
- Reproducible-build timestamp updated to the 2.0.0 release date.

### Test Suite
- 154 mock-backed unit tests + 20 live smoke tests (skipped without env vars). All green on JDK 21 and 25.

## [1.5.1] - 2026-06-05

### Changed
- Dependency maintenance (Dependabot), on JDK 21 + 25:
  - JUnit Jupiter 5.11.4 → 6.1.0 (test scope; JUnit 6 requires Java 17+, satisfied by the Java 21 baseline)
  - Jackson Databind 2.18.2 → 2.22.0
  - AssertJ 3.27.3 → 3.27.7
  - maven-compiler-plugin 3.13.0 → 3.15.0, maven-surefire-plugin 3.5.2 → 3.5.6,
    maven-source-plugin 3.3.1 → 3.4.0, maven-javadoc-plugin 3.11.2 → 3.12.0,
    maven-enforcer-plugin 3.5.0 → 3.6.3
  - GitHub Actions: actions/checkout v4.2.2 → v6.0.3, actions/setup-java v4.7.1 → v5.2.0 (SHA-pinned)

### Held
- OkHttp 4.12.0 → 5.x is **not** taken yet: OkHttp 5 publishes as a Kotlin-Multiplatform artifact, so a plain
  Maven build resolves `com.squareup.okhttp3:okhttp:5.x` to a classless KMP root (`package okhttp3 does not
  exist`). Migrating requires switching to the `okhttp-jvm` artifact and adapting to MockWebServer API changes.
  Tracked separately.

## [1.5.0] - 2026-06-05

### Breaking
- **Removed `AssignmentResource.get(documentId, assignmentId, signerAccessCode)`.** It targeted an undocumented
  route that returns HTTP 404 for every call. Use
  `client.signerSelf.getSign(signerAccessCode)` (`GET /sign`), whose `DocumentDetails` carries the signer-facing
  assignment view.
- **`SignerSelfResource.uploadSignature(...)` now returns `void`** (was `byte[]`). `POST /signature` returns a
  JSON envelope, not an artifact; the method now parses that envelope and raises `ApiException` on an error
  (including an error envelope returned under HTTP 200) instead of returning the raw JSON bytes.

### Fixed
- `AssignmentResource.resetExpiration` now accepts a `null` `expires_at` to clear an assignment's expiration
  and sends `{"expires_at": null}` instead of failing. Added
  `clearExpiration(documentId, assignmentId)` for that intent.
- `AuthenticationResource.resetPassword` no longer requires `token`; the docs mark it optional (it may be
  delivered out-of-band). `email` and `new_password` remain required.
- `FieldResource.validate` no longer throws `NullPointerException` on a `null` value; it forwards
  `{"value": null}` to the API.
- Binary endpoints (document/page/thumbnail/signature download) now surface the server's error message and
  body via `ApiException`, instead of a generic "API request failed with status N".
- `SignerResource.create` duplicate-email recovery now also handles HTTP 400 and 409 for a duplicate. Removed a redundant `toLowerCase` in `findByEmail`.

### Added
- `current_signer`, `page_count`, and `created_by` fields on `DocumentDetails` (signer-facing and public
  document responses were silently dropping these documented fields).
- `step`, `notified`, and `notification_history` on `Signer` (the assignment-signer fields), plus a new
  `AssignmentSignerNotification` model — exposes sequential-signing order, per-signer notified state, and
  delivery history.
- Opt-in retry: `AssinafyClientOptions.setMaxRetries(int)` retries HTTP 429/503 honoring `Retry-After`.
  `ApiException.getRetryAfterSeconds()` surfaces the server's hint regardless.
- Per-method Javadoc (HTTP verb + path) on public resource methods.
- `docs/EXAMPLES.md` now documents every method with full request and response JSON payloads.

### Changed
- **Java toolchain:** compile target raised from Java 17 to **Java 21**; CI now runs `mvn verify` on a JDK
  **21 + 25** matrix (was a single JDK 25 job that never exercised the bytecode floor). `DocumentPage`/
  `TemplatePage` dimensions are now `int` (the API returns integers).
- **GitHub Actions:** actions pinned to commit SHAs, build matrix added, least-privilege permissions kept.
  Added Dependabot and a tag-triggered `release.yml` (GitHub Packages, `packages: write`).
- **pom.xml:** `distributionManagement` (GitHub Packages), a `release` profile that attaches `-sources`/
  `-javadoc` jars, `maven-enforcer-plugin` (JDK 21+/Maven 3.8+), reproducible-build timestamp, SCM/developer
  metadata, and refreshed dependencies (Jackson 2.18.2, JUnit 5.11.4, AssertJ 3.27.3, Surefire 3.5.2). Added a
  Maven Wrapper (`./mvnw`).
- `LiveSmokeTest` now defaults to the **sandbox** base URL (was production) and honors `ASSINAFY_BASE_URL`;
  expanded to cover the document and field lifecycles and the assignment expiration round-trip.

### Test Suite
- 120 mock-backed unit tests + 16 live smoke tests (skipped without env vars). All green on JDK 21 and 25.

## [1.4.0] - 2026-05-27

### Added
- Authentication resource for the documented login, social-login, API-key, and password flows:
  `client.auth.login`, `socialLogin`, `getApiKey`, `createApiKey`, `deleteApiKey`,
  `changePassword`, `requestPasswordReset`, and `resetPassword`.
- Workspace tag resource for `GET/POST/PUT/DELETE /accounts/{account_id}/tags`.
- Document tag helpers for listing, replacing, appending, and detaching tags.
- Signer-facing helpers for `GET /sign`, filtered signer document listing, and signer-scoped
  document artifact download.
- Tag parsing on document and template models, `default_document_tags` parsing on template details,
  document-tag support when creating documents from templates, and sequential-signing `step` support.

### Changed
- Maven now emits Java 17 bytecode with `--release 17` for broader runtime support.
- The client can now be constructed without credentials for public/authentication endpoints; authenticated
  endpoints still require API credentials at the API layer.

### Test Suite
- 108 mock-backed unit tests + 12 live smoke tests (skipped without env vars). All green.

## [1.3.0] - 2026-05-12

### Added
- **Public document endpoints** (no auth required, used by signer landing pages):
  - `client.documents.getPublic(documentId)` → `GET /public/documents/{id}`
  - `client.documents.sendToken(documentId, recipient, channel)` → `PUT /public/documents/{id}/send-token`
- **Signer-facing assignment operations** (authorised via `signer-access-code`):
  - `client.assignments.get(documentId, assignmentId, signerAccessCode)`
  - `client.assignments.sign(documentId, assignmentId, signerAccessCode, entries)`
  - `client.assignments.decline(documentId, assignmentId, signerAccessCode, reason)`
- **Signer Self-Service multi-document flows**:
  - `client.signerSelf.getCurrentDocument(signerId, signerAccessCode)`
  - `client.signerSelf.listDocuments(signerId, signerAccessCode)`
  - `client.signerSelf.signMultiple(signerAccessCode, documentIds)`
  - `client.signerSelf.declineMultiple(signerAccessCode, documentIds, reason)`
- **Image content-type detection** for `signerSelf.uploadSignature` — auto-selects `image/png` vs
  `image/jpeg` from the file header (was hard-coded to PNG).
- `LiveSmokeTest` JUnit class — runs against the real API when `ASSINAFY_API_KEY` and
  `ASSINAFY_ACCOUNT_ID` env vars are set; skipped otherwise.
- New unit-test coverage for `DocumentResource`, `TemplateResource`, and `SignerSelfResource`.

### Changed
- `BaseResource` query-parameter handling unified — `httpGetBinary`, `httpPostBinary`, `httpPut`, and
  `httpPost` now all support a typed `Map<String, String>` for query strings. SignerSelf and
  Assignment resources no longer hand-concatenate access codes into URLs.
- Resource methods that the API documents as returning an empty payload (`data: []`) — `assignments.sign`,
  `assignments.decline`, `signerSelf.signMultiple`, `signerSelf.declineMultiple` — now have a `void`
  signature and use new `httpPutVoid` / `httpPostVoid` helpers, fixing a latent JSON-deserialisation
  bug that surfaced when those endpoints were called.
- Tightened input validation: `assignments.resetExpiration` rejects blank `expires_at`,
  `signerSelf.uploadSignature` requires non-empty image bytes and validates the `type` argument.
- Resource methods now carry per-method Javadoc citing the exact HTTP verb and path.

### Test Suite
- 91 unit tests + 10 live smoke tests (skipped without env vars). All green.

## [1.2.0] - 2026-05-06

### Added
- Initial Java SDK release
- `AssinafyClient` with documented `DocumentResource`, `SignerResource`, `AssignmentResource`, `FieldResource`, `WebhookResource`, and `TemplateResource`
- `uploadAndRequestSignatures` high-level helper
- Full test suite with `MockWebServer`
- Docker Compose support for running tests in a container
- Support for `X-Pagination-*` response headers for paginated endpoints
- Signer lookup and reuse by email
