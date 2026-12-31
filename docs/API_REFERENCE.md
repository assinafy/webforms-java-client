# Assinafy Java SDK API Reference

The SDK covers the operations published in the [API documentation](https://api.assinafy.com.br/v1/docs) that an
API key or OAuth application calls. The Authentication group — login, two-factor login and enrollment, social
login, passwords and API keys — stays in the Assinafy app. Paths omit the `/v1` prefix, except
for the OAuth protected-resource metadata, which the API serves at its host root.

## Client surface

Construct with `new AssinafyClient(options)`, `AssinafyClient.create(apiKey, accountId[, configurator])`, or
`AssinafyClient.fromConfig(map)`. The client exposes `accounts`, `users`, `oauth`, `documents`,
`contracts`, `envelopes`, `scheduledSends`, `embed`, `signers`, `assignments`, `fields`, `templates`, `tags`, `teams`, `webhooks`, and `signerSelf`.
`getBaseUrl()` returns
the normalized base URL; `getHttpClient()` exposes the configured OkHttp client for advanced integration and
diagnostics.

| `AssinafyClientOptions` property | Default | Meaning |
|---|---|---|
| `apiKey` | null | Preferred `X-Api-Key` credential |
| `token` | null | Bearer credential, used only when no API key is set |
| `accountId` | null | Default workspace for account-scoped methods |
| `baseUrl` | Production URL | HTTPS API root; loopback HTTP is accepted only for local tests |
| `acceptLanguage` | null | Optional `Accept-Language` header on the API origin, e.g. `en` or `pt-BR` |
| `timeoutMs` | 30,000 | Connect, read, and write timeout; must be positive |
| `maxRetries` | 0 | Number of additional attempts for safe reads on 429/503; must be non-negative |

Every option has a `getX()` accessor and fluent `setX(value)`. Request payload setters are also fluent. Response
model getters map the snake_case wire properties listed in the response catalog to ordinary Java camelCase
names; response setters exist for Jackson deserialization. Immutable response records expose component accessors such
as `id()`, `documents()`, and `secret()`; their nullable components preserve omitted server fields.

`fromConfig` accepts `accept_language` or `acceptLanguage`. The first supported language controls API messages
and field errors. Read stable error codes for branching. Without a header, the API uses the user's or signer's
preference, falling back to Brazilian Portuguese. Email and push use the recipient's preference. WhatsApp
messages are in Brazilian Portuguese.

## Environments and authentication

| Environment | Base URL |
|---|---|
| Production | `https://api.assinafy.com.br/v1` |
| Sandbox | `https://sandbox.assinafy.com.br/v1` |

Set an API key with `AssinafyClientOptions.setApiKey`; it is sent as `X-Api-Key`. If no API key is set,
`setToken` is sent as `Authorization: Bearer <token>`. Account-scoped overloads use the explicit `accountId`
when supplied and otherwise use `AssinafyClientOptions.accountId`.

Signer-facing methods take a `signerAccessCode` and send it as the `signer-access-code` query parameter. A
`null` or blank code is rejected before any request, and a request carrying the code never also carries the
client's API key or bearer token. Routes that accept either a signer code or workspace credentials have separate
`...AsWorkspace` methods for the workspace form: `signerSelf.listDocumentsAsWorkspace`,
`signerSelf.searchDocumentsAsWorkspace`, `signerSelf.searchDocumentsPageAsWorkspace`, `fields.validateAsWorkspace`
and `fields.validateMultipleAsWorkspace`. The `documents` resource offers separate `...AsSigner` methods for
document details, the original PDF, the thumbnail and page images. The
document verification and public-document lookup/token routes are public. Signer original downloads require a
signer access code. Certified copies use the separate bearer download token, without workspace credentials. The three
OAuth endpoints that precede a token are also usable before authentication.

An OAuth access token is a bearer credential: set it with `setToken` and it is sent as
`Authorization: Bearer`. The API refuses an OAuth token supplied as `X-Api-Key` or in the query string. A token
is scoped to the one workspace the user chose; calling any other workspace answers 403.

Path identifiers must be non-blank URL-unreserved values (`A-Z`, `a-z`, `0-9`, `.`, `_`, `~`, `-`). The SDK
rejects unsafe path input before a request is sent; query values are URL-encoded by OkHttp.

Never put an API key or access token in browser code, source control, logs, examples, or exception messages.

## JSON envelopes, binary responses, pagination, and retries

Successful JSON endpoints return:

```json
{
  "status": 200,
  "message": "",
  "data": {}
}
```

The SDK returns only `data`. It raises `ApiException` when the HTTP response is not successful or when the
logical envelope `status` is `400` or greater, including an error envelope carried by HTTP 200. `ApiException`
exposes the status, response body, rate-limit headers, and retry hint. Resource, client, payload, and typed record
validation raises `ValidationException`. Transport failures raise `NetworkException`.

Use `ApiException.getStatusCode()`, `getResponseBody()`, and `getRetryAfterSeconds()` for diagnostics and
caller-managed backoff. `getRateLimitLimit()`, `getRateLimitRemaining()`, and `getRateLimitReset()` carry the
`X-Rate-Limit-Limit`, `X-Rate-Limit-Remaining`, and `X-Rate-Limit-Reset` headers of the failed response (`null`
when absent). Past the limit the API answers 429 with `Retry-After` in seconds, surfaced by
`getRetryAfterSeconds()`. `getOAuthError()` carries the RFC 6749 error code of an OAuth failure, read from a flat
`{ "error": string, "error_description": string }` body or from a `WWW-Authenticate` challenge; on an
`insufficient_scope` rejection `getRequiredScope()` names the scope to reconnect with, or is null when the API
sends no challenge. A matching error
in the body preserves the scope from the challenge. If the codes differ, the body takes precedence.
`ApiException.getErrors()` lists the response's field-level refusals as `FieldError(field, code, message)`
records (empty when the refusal names no field). `ValidationException.getErrors()` returns client-side
validation details when present.

The standard error body is `{ "status": integer, "message": string, "data": object|null, "code"?: string,
"errors"?: [{ "field": string|null, "code": string, "message": string }] }`. Field codes include `Required`,
`UnknownField` and `Invalid`; contract routes add [their own](#tracked-contracts). Read the top-level string
code with `ApiException.getCode()` (null when absent); do not branch on translated messages. See
[refusal codes](#refusal-codes) for the action each one calls for. Callers should
handle both 400 and 422 as validation failures. A blocked account deletion may also include
`restrictions: [{ "code": "ActivePaidSubscription"|"PendingDocuments", "message": string,
"account_ids": [string, ...] }]`. The SDK preserves the complete error JSON in
`ApiException.getResponseBody()`. Per-operation status codes are listed below; authentication, authorization,
content-type, rate-limit, and infrastructure layers can also return 403, 415, 429, or 503.

### Refusal codes

| Status | `getCode()` | Action |
|---|---|---|
| 400 | `SignerDataUnconfirmed` | The signer confirms their data, then retry |
| 400 | `TermsNotAccepted` | The signer accepts the terms with `signerSelf.acceptTerms` |
| 400 | `EmailVerificationRequired`, `WhatsappVerificationRequired` | The signer enters the code sent to that channel |
| 400 | `IdentityVerificationRequired` | Read the check's status; with the signer's consent start it when `can_start` is true. `InReview` and `Approved` permit signing |
| 400 | `DigitalCertificateRequired` | Send the signer to the signing page to use their certificate |
| 400 | `SignatureImageInvalid`, `SignatureImageBlank` | Upload another PNG or JPEG |
| 400 | `SignatureMissing`, `InitialsMissing` | The signer creates the missing image, then confirms again |
| 400 | `ScrollToEndRequired` | The signer reaches the end of the document first |
| 400 | `InsufficientDocuments`, `InsufficientCredits` | Add documents or credits; do not retry |
| 400 | `InvalidEmail` | Ask for another address |
| 403 | `PlanRestricted` | The plan lacks the feature; do not retry |
| 403 | `FreePlanSignerLimit` | Send to fewer signers or upgrade the plan |
| 403 | `FreeWorkspaceLimit` | The owner already has the maximum number of free workspaces |
| 403 | `InactiveWorkspaceMember` | List the user's workspaces again |
| 403 | `UserInactive` | The user was deactivated |
| 403 | `InsufficientScope` | Reconnect with the scope named by `getRequiredScope()`, or by the message when it is null |
| 404 | `NoContractTerms` | The document exists but has no contract terms |
| 409 | `DocumentNotReady` | Read the document status and wait |
| 409 | `DocumentClosed`, `EnvelopeClosed` | The document or envelope has ended; do not retry |
| 409 | `DocumentAssigned` | `unassigned_only` found an assignment; nothing was deleted |
| 409 | `EnvelopeOpen` | Cancel the envelope before deleting it |
| 409 | `CreditCeilingExceeded` | Estimate again; nothing was charged |
| 409 | `IdempotencyKeyInUse` | The first request is still running; submit the same key later |
| 409 | `TagInUse` | Detach the tag or delete it with `force` |
| 409 | `ContractChanged` | Read the contract again |
| 409 | `OwnerMfaRequired` | The owner turns on MFA first |
| 429 | `FreePlanEmailLimit` | Wait `getRetryAfterSeconds()`, which can be hours |
| 429 | `FreePlanEmailLimitExceeded` | One send exceeds a whole day's email limit; send to fewer signers |

### Idempotent creation

These methods accept an `idempotencyKey` before the account override: `accounts.create(payload, key)`,
`documents.upload(file, teamId, key, accountId)`, `documents.upload(bytes, fileName, teamId, key, accountId)`,
`signers.create(payload, key, accountId)`, `fields.create(payload, key, accountId)`,
`tags.create(payload, params, key, accountId)` and `teams.create(name, visibility, key, accountId)`.
Save a new case-sensitive key for each record before sending it. The SDK accepts printable ASCII without leading
or trailing spaces; null or an empty key sends no header. After a lost response, submit the same key to
receive the record the first request created as it is now, whatever the new body says. The key belongs to its user (and
OAuth app), workspace and route while that user is a workspace member. A refused request leaves the key free.
A deleted record answers 404 and a request still running answers 409 `IdempotencyKeyInUse`. For an OAuth token
the key takes effect only with the resource's `read` scope. Assignments, envelopes and template documents have
[their own key rules](#assignment-create-and-estimate).

### Binary responses and pagination

These downloads are raw binary responses rather than JSON envelopes and return `byte[]`:

- account logo;
- document `original`, `certificated`, `certificate-page`, `pades`, or `bundle` artifact;
- document thumbnail and page image;
- saved signer `signature` or `initial` image;
- signer document artifact;
- biometric review evidence image or document PDF.

Paginated methods return `PaginatedResult<T>`. `getData()` is the response `data` array and `getMeta()` contains
`currentPage`, `perPage`, `total`, and `lastPage`, read from `X-Pagination-Current-Page`,
`X-Pagination-Per-Page`, `X-Pagination-Total-Count`, and `X-Pagination-Page-Count`. Without pagination headers,
as on `fields.list()`, `getMeta()` returns null. Query maps may use
`per-page`, `per_page`, or `perPage`; the SDK sends `per-page`.

`maxRetries` defaults to zero and controls additional SDK retries. OkHttp may recover connections and retry
safe reads independently. When enabled, the SDK retries only safe `GET`, `HEAD`, and `OPTIONS` requests
that receive 429 or 503. It honors numeric `Retry-After` or `X-Rate-Limit-Reset`, caps the wait at 30 seconds,
and preserves thread interruption. It never automatically replays uploads, creates, updates, deletes,
notifications, or signatures. Mutating requests follow no redirects, including HTTP 302, 307, and 308;
the original response is surfaced as `ApiException`.

## Request payload catalog

An asterisk marks a required field. Jackson omits null optional properties unless a method explicitly uses
null to clear a value.

| Name / Java input | JSON, multipart, or form request |
|---|---|
| `AccountPayload` | `name*` on create (`string`), `name` on update, `primary_color` and `secondary_color` (six hexadecimal digits without `#`, or null to clear), `notification_sender_type` (`User` or `Account`), update-only `require_mfa` (boolean) |
| Account delete | `{ "force": boolean }`; `true` also cancels an active paid subscription |
| Account logo upload | `multipart/form-data` with binary image `file*` |
| Document upload | `multipart/form-data` with `file*`: a PDF, or a `.doc`, `.docx` or `.odt` file converted to PDF; at most 25 MB and 2,000 pages |
| Document rename | `{ "name": string* }`, maximum 255 characters |
| Document tag replace/append | `{ "tags": [tagName, ...] }`, up to 1,000 names |
| `DocumentContractInput` | Non-empty partial contract terms or amendment link; properties and null semantics are listed under [Tracked contracts](#tracked-contracts) |
| `ContractRenewalPayload` | Any of `end_date`, `value`, `term`, `updated_at`; `term` is required unless an explicit later `end_date` is sent |
| `ContractTerminationPayload` | Optional `reason` (maximum 500 characters) and `updated_at` write precondition |
| Public token | `{ "channel": "email"*, "recipient": signer-email* }` |
| `CreateSignerPayload` | `{ "full_name": string*, "email": string?, "whatsapp_phone_number": E.164?, "government_id": CPF/CNPJ? }` |
| `UpdateSignerPayload` | Any non-empty subset of `full_name`, `email`, `whatsapp_phone_number`, `government_id` (CPF/CNPJ); an empty contact/identifier value clears it, while `null` omits it. Optional `cancel_previous_links` (boolean) accompanies a changed channel |
| Assignment expiration | `{ "expires_at": ISO-8601 date-time\|null* }`; `clearExpiration` sends `null` to remove the expiration |
| Assignment decline | `{ "decline_reason": string* }`, at most 2000 characters |
| `AssignmentSignEntry[]` | `[{ "itemId": string*, "fieldId": string*, "pageId": string*, "value": string or null }, ...]`. With `sign`, numbers and booleans are also supported |
| Multi-sign | `{ "document_ids": [string, ...]* }` |
| Multi-decline | `{ "document_ids": [string, ...]*, "decline_reason": string* }`, reason at most 2000 characters |
| Signer verification (Email or Whatsapp) | `{ "verification-code": string* }` |
| Biometric session start | `{ "consent": true* }`; explicit signer consent is required |
| Biometric review decision | `{ "decision": "Approved"\|"Rejected"*, "note": string\|null? }`; note at most 2000 characters |
| `ConfirmSignerDataPayload` | `email?`, `whatsapp_phone_number?`, `has_accepted_terms?`; the API ignores the deprecated `full_name`/`government_id` setters (update the contact with `signers.update`) |
| `CreateFieldPayload` | `{ "type": string*, "name": string*, "choices": string[]?, "display": "menu" or "radio"?, "regex": string\|null?, "is_required": boolean?, "is_active": boolean? }` |
| `UpdateFieldPayload` | Any of `type`, `name`, `choices`, `display`, `regex`, `is_required`, `is_active`. Use `clearRegex()` or `setDisplay(null)` for explicit nulls |
| Single field validation | `{ "value": any* }` |
| `FieldValidationPayload[]` | `[{ "field_id": string*, "value": any* }, ...]` |
| `CreateTagPayload` | `{ "name": string*, "color": six-digit-hex\|null? }`; name is at most 64 characters |
| `UpdateTagPayload` | Any of `name`, `color`; `clearColor()` deliberately sends `"color": null` |
| Signature image upload | Raw PNG or JPEG bytes; query `type=signature\|initial`, optional `reuse=true\|false` |
| OAuth token exchange | `application/x-www-form-urlencoded` with `grant_type=authorization_code`*, `code`*, `redirect_uri`*, `code_verifier`*, `client_id`*, `client_secret`?, `resource` |
| OAuth token refresh | `application/x-www-form-urlencoded` with `grant_type=refresh_token`*, `refresh_token`*, `client_id`*, `client_secret`? |
| OAuth token revocation | `application/x-www-form-urlencoded` with `token`*, `token_type_hint` (`access_token`\|`refresh_token`)?, `client_id`*, `client_secret`? |

On signer updates, `full_name` cannot be cleared. Changing or clearing an email/WhatsApp channel already
verified on an in-flight document returns HTTP 400; changing an unverified channel rotates its pending access
and verification codes, so resend the invitation. A resend returns 400 when the signer's identity check was
declined or abandoned. Resetting an assignment to the expiration it already has notifies nobody.

The API checks a field's `regex` only for the `text`, `personName` and `companyName` types. With a `regex`, a
value longer than 10,000 characters is invalid.

`setCancelPreviousLinks(true)` also replaces the links that open a document without a code, used by
`DigitalCertificate` and `IdDocumentFaceMatchBasic` signers, when the update changes the email or WhatsApp
number they were sent to. The new contact counts as the one invited and receives the signed copy. Nothing is
sent, so use the resend operation next. A signer who has signed keeps their link; in an
envelope, once they have signed all its documents. False or null keeps earlier
links working. The API answers 400 when true accompanies a cleared channel.

Append and replace document tags by name. An unknown string creates a tag, even when it looks like an ID.
Use IDs to filter documents and detach individual tags. To request usage, pass a query map followed by
the account ID or null. All routes returning tags accept `expand` with comma-separated
`in_use`, `documents_count`, `templates_count` and `default_for_templates_count`. An unrequested field is
null. In a workspace with teams, reading document counts or usage and deleting a tag require visibility
across all teams. Forced deletion removes associations with documents and templates.

A `choice` field requires 2–20 distinct options, each 1–100 Windows-1252 characters without surrounding
spaces, controls, angle brackets or HTML entities. Use `menu` (default) or `radio`. Updating the options
affects future assignments. Existing items retain the choices offered at creation and use the current
display setting. Omitting `display` on update leaves it unchanged. Explicit null resets it to `menu`.
A required `checkbox` must be true. See [field examples](EXAMPLES.md#field-definitions).

### Assignment create and estimate

`CreateAssignmentPayload` produces this body. The SDK defaults an omitted `method` to `virtual`; virtual
assignments require at least one signer. A `collect` assignment takes its signers from the fields in
`entries`. For immediate creation, omit `signers` to use the default methods. If supplied, each signer
must own a field for each [signing capacity](#signing-capacity-and-watchers). Estimates and scheduled sends require explicit signers.

Use `setSigners(List<SignerRef>)` when setting verification, notification, capacity, embedding, or step. `setSignerStrings(...)` and
`setSignerIds(...)` convert IDs to plain signer references; the most recently used signer setter wins.

```json
{
  "method": "virtual | collect",
  "approvers": [{"id": "reviewer-id", "verification_method": "Email"}],
  "allow_handoff": true,
  "signers": [
    {
      "id": "signer-id",
      "verification_method": "Email | Whatsapp | DigitalCertificate | IdDocumentFaceMatchBasic",
      "notification_methods": ["Email | Whatsapp"],
      "step": 1,
      "sign_as": "Witness",
      "embedded": false
    }
  ],
  "entries": [
    {
      "page_id": "page-id",
      "fields": [
        {
          "signer_id": "signer-id",
          "field_id": "field-id",
          "sign_as": "Witness",
          "field_name": "Job title",
          "field_required": false,
          "display_settings": {
            "left": 100,
            "top": 100,
            "width": 240,
            "height": 40,
            "fontFamily": "Arial",
            "fontSize": 12,
            "backgroundColor": "#ffffff"
          }
        }
      ]
    }
  ],
  "message": "Please sign",
  "expires_at": "2026-12-31T23:59:59Z",
  "copy_receiver_ids": ["signer-id"],
  "reminder": "daily | weekly",
  "require_scroll_to_end": true,
  "require_signature_image": true,
  "hide_signers": true,
  "hide_signer_count": true,
  "max_total_credits": 1.25
}
```

The typed collect request is assembled with `CollectAssignmentEntry`, `CollectFieldPlacement`, and
`DisplaySettings`:

```java
CreateAssignmentPayload collect = new CreateAssignmentPayload()
    .setMethod("collect")
    .setSignerStrings(signerId)
    .setCollectEntries(List.of(new CollectAssignmentEntry(pageId, List.of(
        new CollectFieldPlacement(signerId, fieldId,
            new DisplaySettings(100, 100, 240, 40, 12))))));
```

The six-argument `CollectFieldPlacement(signerId, fieldId, displaySettings, signAs, fieldName, fieldRequired)`
adjusts one document without changing the field definition. `field_name` is plain text of at most 255
characters shown to the signer. `field_required` decides whether the value is needed. Null omits either one and
keeps the definition's setting. Neither applies to `signature`, `initial` or `signatureDate` fields.
`AssignmentItem.getFieldName()` returns the name used, or null for the definition's own name.

The estimate endpoint accepts `method`, `signers`, `entries`, `approvers`, `allow_handoff`, `hide_signers`
and `hide_signer_count`. Every estimate requires non-empty
`signers`. Collect estimates need `entries` only when a contact is listed twice, once per capacity. Each estimate signer
accepts the same fields as creation. Signer IDs are optional for estimates without approvers. Include them to price a contact
signing in two capacities once. Estimates omit `message`, `expires_at`, `copy_receiver_ids`, `reminder`,
`require_scroll_to_end`, `require_signature_image` and `max_total_credits`.

For immediate creation, `assignments.create(documentId, payload, idempotencyKey)` sends the key as an
`Idempotency-Key` header. Save a unique case-sensitive key per document before sending. If the response
is lost, explicitly submit the same key to retrieve the current `Assignment` without another charge or
invitation. The key never expires and the first successful request determines the assignment. An in-flight
request can return HTTP 409 `IdempotencyKeyInUse`. Without a key, read `documents.details(documentId)`
to check for an assignment. A document can have only one. OAuth callers need `documents:write` to send
and `documents:read` for the key to take effect. Scheduling and estimates take no key.

`setRequireSignatureImage(true)` requires a saved signature image for virtual signing. False disables this
requirement and null omits the field. Set it on `CreateAssignmentPayload`, `UploadAndRequestSignaturesOptions`,
`CreateEnvelopePayload` or `CreateDocumentFromTemplateOptions`. Scheduled assignments and envelopes retain
the setting. Every document added to an envelope inherits it. The setting does not change the price.
Collect signing always requires both a signature and initials. Digital certificate signers need neither.

A missing signature returns HTTP 400 `SignatureMissing` for single or multiple signing. Missing collect
initials return `InitialsMissing`. Read `signerSelf.getSelf(code)` for `has_signature`, `has_initial` and
`is_signature_reusable`. An existing image counts. Obtain the signer's choice before reusing or replacing it.
`uploadSignature` stores one PNG or JPEG per type for future signatures. Omit `reuse` to leave the preference
unchanged. A completed signature retains the images used at signing. See the [image
flow](EXAMPLES.md#signature-images).

`setHideSigners(true)` hides signers from each other on a paid plan (403 `PlanRestricted` otherwise). With a
signer's code, responses and messages name no other signer, approver or copy receiver, and each signer's
certified copy shows only their own fields, signature and events, plus how many others signed. Whoever sent the
document is still named, even when they also sign. [Watchers](#signing-capacity-and-watchers) are told who
declined, including a signer who is one of them. The sender, approvers and copy receivers still receive the whole
document. Add `setHideSignerCount(true)` to hide how many people sign; the API accepts
it only with `hide_signers: true`, and public verification then returns null `signer_count` and
`completed_count`. Set both on `CreateAssignmentPayload`, `CreateEnvelopePayload` or
`CreateDocumentFromTemplateOptions`. They cannot be combined with a `DigitalCertificate` signer, do not change the
price and cannot be edited after creation. The text of the document itself is unchanged. `Assignment` returns
`hide_signers` and `hide_signer_count` only when true. See [hidden signers](EXAMPLES.md#hide-signers-from-each-other).

`setRequireScrollToEnd(true)` applies to immediate and scheduled assignments. False or omission leaves
scrolling optional. Read `getSign(code, null, "require_scroll_to_end", null)` before signing. An open
view includes the boolean, while closed or unexpanded views leave `getRequireScrollToEnd()` null.
Pass true as the last argument to `sign`, `signEntries` or `signMultiple` only after the signer reaches
the end of each document being signed. This sends `scrolled_to_end=true` in the query. Existing overloads
and false omit it. Without a required declaration the API returns 400 `ScrollToEndRequired` and signs
nothing. The certificate records the page's declaration. It cannot establish that the signer read the text.

`reminder` schedules automatic email reminders for each signer who has not signed. It accepts `daily` or
`weekly`, sends at most five per signer on business days, and is omitted for no automatic reminders. A signer
can stop them with `signerSelf.stopReminders`; manual reminders and deadline notices remain enabled. Envelopes
use the same values and send one reminder covering the signer's remaining documents. Envelope estimates validate
the reminder value but do not price it.

Verification and notification are coupled. If neither is supplied both default to `Email`; supplying only one
lets the API infer the other. `Email` verification pairs with `Email`, `Whatsapp` with `Whatsapp`, and
`DigitalCertificate` and `IdDocumentFaceMatchBasic` with either notification channel. The SDK rejects multiple channels, mismatched Email/Whatsapp pairs and embedded certificate or biometric
signers before sending. An omitted channel lets the API infer it.
Sequential `step` values must be positive, contiguous from 1, and supplied for every signer when used.

`DigitalCertificate` requires `method: "virtual"`, the account feature, a CPF or CNPJ in the signer's
`government_id`, and a step that contains only that signer. A CPF requires that
person's certificate; a CNPJ requires an e-CNPJ for that company. It adds 0.45 credits per signer
(`SignatureDigitalCertificate`) plus notification cost. The certificate flow completes the signer's virtual
item; the ordinary field-signing endpoint refuses certificate signers, so a certificate signer cannot complete
a `collect` assignment.

`assignments.create` and `assignments.estimateCost` reject `DigitalCertificate` with `method: "collect"`
before sending a request. The resulting `ValidationException` has
`getErrors().get("code") == AssignmentResource.DIGITAL_CERTIFICATE_REQUIRES_VIRTUAL_METHOD`, whose stable
value is `digital_certificate_requires_virtual_method`; `getErrors().get("method")` is `"collect"`.
Assignment creation also rejects a certificate signer that shares a step with any other signer.
Estimates forward the steps for server validation. The local creation error uses
`AssignmentResource.DIGITAL_CERTIFICATE_REQUIRES_EXCLUSIVE_STEP`, whose stable value is
`digital_certificate_requires_exclusive_step`, and includes the conflicting `step` in `getErrors()`.

The signer completes the ICP-Brasil Web PKI flow in a browser, through the
`POST /signers/certificate/start` and `POST /signers/certificate/complete` routes, which the API deploys but
publishes no schema for and which this server-side SDK therefore does not wrap. Download the resulting qualified
PDF with artifact name `pades`.

### Approvals, handoffs and replacements

These features require a paid plan. For immediate and scheduled assignments, set `approvers` to a list
of `Approver(id, verificationMethod)` contacts. Each ID must be distinct from the other reviewers and
the signers. Include at least one identified signer. The optional `verification_method` is `Email`
by default or `Whatsapp`. Include reviewers in the estimate to price their invitations. Every reviewer
must approve before the first signing step. An approval creates no signature. The signing capacity
`sign_as: "Approve"` still requests a signature.

After verification, use `signerSelf.getWorkflow(code)`. The signing view can also expose
`current_signer.role` for an approver or `current_signer.allow_handoff` for a signer. For approval,
send `scrolled_to_end` in the JSON body, true only after reaching the end. Reject with
`assignments.decline` and a `decline_reason` to stop the document. All three participant operations
use only the `signer-access-code` query parameter.

For assignments and envelopes, `allow_handoff` defaults to false. A verified, non-embedded Email or
Whatsapp signer can transfer once when `handoff` is non-null. A sender can separately preview a pending
signer replacement using workspace credentials. Both flows include every eligible pending document
in the envelope. Pass `preview.documentIds()` unchanged. A 409 requires a fresh preview and decision.
Successful transfers expire old pending links and keep completed signatures and field placements.

| Request | JSON fields |
|---|---|
| Handoff | `document_ids: string[]`, `full_name: string`, `reason: string`, `email?: string`, `whatsapp_phone_number?: string`. Use a new recipient with the contacts required by `channels`. The SDK omits government ID. |
| Sender replacement | `document_ids: string[]`, `signer_id: string` (different existing contact), `reason: string`, `max_total_credits?: number` (non-negative `BigDecimal`) |

Use a nonblank plain-text reason of up to 255 characters. An active replacement can charge one invitation
at the original channel price. The participant preview reports zero credits. The sender preview shows the
current cost, zero before the signing step starts. Approval, handoff and replacement return `data: []`
on success. See [complete requests and responses](EXAMPLES.md#approvals-handoffs-and-replacements).

### Biometric identity verification

`IdDocumentFaceMatchBasic` requires the account feature and a valid CPF in `government_id`. Estimate its
per-signer fee and notification cost before creation. It uses hosted ID capture, face matching, and liveness.
The signer explicitly consents through `signerSelf.startIdentityVerification(code, true)`, which returns a
capture bearer URL. Open it unchanged, including its fragment; keep it out of logs and browser storage.
`IdentityVerificationSession` and `IdentityVerificationStatus` redact the URL in `toString()`.

`signerSelf.getIdentityVerification(code)` returns `can_start`, `status`, `url`, `expires_at`, and `completed_at`.
A session can start only before a session exists or after it expires before submission. Pending, InReview,
Approved, Declined, and Abandoned sessions cannot restart. Resends preserve the session, and restarting an
expired session does not charge again. A declined or abandoned verification needs a new document and assignment.

InReview permits viewing, data confirmation, and signing. Certification waits for every review's approval;
a document whose signers have all signed waits in `pending_identity_review`. An account reviewer reads
`assignments.getIdentityVerification(documentId, assignmentId, signerId)` and downloads the names in `images`
using `downloadIdentityVerificationImage(..., name)`. The API returns JPEG, PNG, or PDF with no-store caching;
images are available only while the review is open and return 404 after a decision. Handle evidence as private data.

`assignments.reviewIdentityVerification(..., decision, note)` accepts only `Approved` or `Rejected`.
Approval permits certification once every signer has signed and every review is approved. Rejection sets
`rejected_by_user` and sends cancellation notices to all signers and copy receivers. The note is private,
recorded in activities, and sent to the provider; the signer receives no separate decision message.
Direct provider approval has no review evidence here; its summary is on the `signer_identity_verified` activity.

### OAuth 2.1 authorization-code flow

`client.oauth` covers applications that act in **other people's** workspaces with those users' permission. An
integration automating its own workspace keeps using an API key and needs none of this.

The browser-facing authorization page lives on the authorization server, `https://auth.assinafy.com.br`; the
token, revoke, and userinfo endpoints live on this API. PKCE with `S256` is mandatory for every application,
confidential ones included.

```java
String verifier = OAuthResource.generateCodeVerifier();   // 43 chars from A-Z a-z 0-9 - . _ ~
String state = OAuthResource.generateState();
// Persist verifier and state in the user's session, then redirect the browser to:
String url = client.oauth.authorizationUrl(
        new OAuthAuthorizationRequest("client-id", "https://myapp.example/oauth/callback")
                .setScopes(List.of("documents:read", "documents:write", "offline_access"))
                .setState(state)
                .setCodeVerifier(verifier));
```

`authorizationUrl` fixes `response_type=code` and `code_challenge_method=S256`, derives `code_challenge` as the
base64url SHA-256 of the verifier, and defaults `resource` to the client's API origin.
When protected-resource metadata publishes a different canonical identifier, pass it to `setResource(...)`
and the six-argument `exchangeAuthorizationCode(..., resource)` overload. Both values must match exactly
or the API returns `invalid_target`. Use `setAuthorizationEndpoint(...)` for the authorization endpoint
published by that environment's authorization server; it must use HTTPS without credentials, query or fragment.
Add `setNonce(...)` when requesting `openid`. Without an override the URL targets the authorization server of the
configured environment: `https://auth.assinafy.com.br` for production (resource `https://api.assinafy.com.br`) and
`https://auth-sandbox.assinafy.com.br` for the sandbox (resource `https://sandbox.assinafy.com.br`). Validate
callback `iss` against that issuer. Metadata and discovery must come from trusted configured origins. The token
and revoke requests authenticate the application in their form body and never carry the client's API key or
bearer token.

| Scope | Grants |
|---|---|
| `documents:read` | Read documents, envelopes, contracts, signers, assignments, activity, fields, tags, notifications, webhook event types and dispatch history |
| `documents:write` | Manage documents, envelopes, contracts, signers, assignments, fields and tags. Estimate costs, validate fields, schedule sends and file documents or envelopes under teams |
| `documents:read` and `documents:write` | List scheduled sends and recover an assignment by idempotency key |
| `templates:read` | Read templates and their roles and fields |
| `templates:write` | Generate a document from a template, estimate the cost or move the template to a team |
| `account:read` | Read the workspace profile, branding, signing features, statistics, webhook subscription and endpoints |
| `teams:read` | List workspace teams |
| `teams:write` | Administer teams, members and bulk moves as a workspace owner |
| `webhooks:write` | Manage subscriptions and endpoints, test delivery, retry a dispatch and rotate a signing secret |
| `openid` | Identify the user and enable `GET /oauth/userinfo` |
| `profile` | Include the user's name in the `id_token` and userinfo claims |
| `email` | Include the user's email and its verification status in those claims |
| `offline_access` | Receive a refresh token; never appears in the granted `scope` of an access token |

`accounts.list()` needs no particular scope and returns just the authorized workspace. Third-party OAuth
apps cannot manage billing, workspace identity or lifecycle, credential reach, personal preferences,
notification policy, retention, watchers, embed sessions, signer replacements or biometric evidence and
decisions. Reading an existing webhook secret requires an API key or user session. Save the secret returned
when signing is enabled or the key rotates.

On the redirect URI, verify `state` against the stored value and `iss` against
`https://auth.assinafy.com.br` before using the code. The code is single-use and expires 60 seconds after
approval:

```java
OAuthTokens tokens = client.oauth.exchangeAuthorizationCode(
        "client-id", "client-secret", code, "https://myapp.example/oauth/callback", verifier);
```

Access tokens last one hour. A refresh token is valid for 30 days and every refresh returns a new one with a
fresh 30 days, so a connection only expires after 30 days without a refresh. `refreshToken(...)` returns a
**new** refresh token and retires the old one, so store the new value before using the response and refresh one
at a time per connection — a reused refresh token is indistinguishable from a stolen one and ends the whole
connection. A refresh response must include a nonblank `access_token` and a new, nonblank `refresh_token`.
Otherwise the SDK raises `ValidationException`. The user must reconnect because the old token may be retired. A client keeps the
token it was built with, so call the API through one built with the renewed access token.

An application that Assinafy has not verified holds at most 25 active connections, one per user and workspace.
The authorize and token endpoints share 50 requests per minute for each IP address.

The SDK sends each token and revoke request once: `client.oauth` follows no redirects, and OkHttp never re-sends
one on its own — not after a connection failure, a `408`, or a `503` with `Retry-After: 0`. A dropped call
raises `NetworkException`, and such a response `ApiException`. Do not re-send a refresh token after a failure
that may have reached the server either: re-read storage, continue only if it holds a different, newer token,
and otherwise ask the user to reconnect. Only a `NetworkException` caused by `UnknownHostException`,
`ConnectException`, or `SSLHandshakeException` happened before sending and is safe to retry.

Redirect URIs must be HTTPS, carry no fragment, and match a registered value character for character; the SDK
rejects a malformed one before sending a request. A code verifier outside the RFC 7636 grammar of 43 to 128
unreserved characters is likewise rejected locally rather than returning `invalid_grant`.

### Assignment collect submission

For `virtual` signing, confirm the signer's data and terms, complete the chosen verification and send `[]`.
For `collect`, upload both `signature` and `initial` images even when the form has no initials field.
Provide all required item values. The API fills the read-only signature date and allows optional fields
to remain empty. `AssignmentResource.signEntries` sends the following array directly.

```json
[
  {
    "itemId": "assignment-item-id",
    "fieldId": "field-id",
    "pageId": "page-id",
    "value": "Captured value"
  }
]
```

Use `AssignmentSignEntry` for text, an exact choice or a null optional value. For mixed forms use
`assignments.sign` with a list of entries and maps. A checkbox takes a JSON boolean and a number field
also accepts a JSON number. Signature and initial fields use stored images. The server fills the signing date.

### Document from template

`CreateDocumentFromTemplateOptions` and `TemplateSigner` produce:

```json
{
  "signers": [
    {
      "role_id": "template-role-id",
      "sign_as": "Witness",
      "id": "existing-signer-id",
      "email": "signer@example.com",
      "name": "Example Signer",
      "whatsapp_phone_number": "+5548999990000",
      "verification_method": "Email | Whatsapp | DigitalCertificate | IdDocumentFaceMatchBasic",
      "notification_methods": ["Email | Whatsapp"],
      "step": 1,
      "embedded": false
    }
  ],
  "editor_fields": [
    { "field_id": "template-field-id", "value": "Value" }
  ],
  "name": "Generated document name",
  "message": "Please sign",
  "expires_at": "2026-12-31T23:59:59Z",
  "team_id": "team-id",
  "require_signature_image": true,
  "hide_signers": true,
  "hide_signer_count": true,
  "max_total_credits": 2.50,
  "tags": ["Contract", "Generated"]
}
```

Creation requires `role_id` and either `id` or `email` for each signer role. When `id` is absent, the API
reuses the account signer with that email or creates one, so `name` is required. `whatsapp_phone_number` is
required for a signer on WhatsApp. Editor roles take no signer entry, and a `CopyReceiver` role takes one only for
someone who should receive the certified document. Send a non-empty value for every editor field.
When both are sent, `id` wins. The four-argument `estimateCostFromTemplate` sends only the optional
`require_signature_image`, `hide_signers` and `hide_signer_count` settings from `options` along with `signers`.
Estimation sends each signer as
`{ "role_id"*, "verification_method", "notification_methods", "sign_as", "step", "embedded" }`; contact details
are not sent.
Template default tags are always applied and `tags` are
merged on top. Use `new TemplateEditorField(fieldId, value)` with `setTemplateEditorFields`; the untyped
`setEditorFields(List<?>)` overload remains available for raw maps.

The API derives a template assignment's method from its placed fields and rejects a certificate signer when
that role has placed fields. Both `documents.createFromTemplate` and `documents.estimateCostFromTemplate`
leave certificate-step validation to the server, which knows each role’s signer/copy-receiver type.

### Tracked contracts

`DocumentContractInput` is a partial update. An uncalled setter omits the property; a called setter includes it
even when its value is null. Null clears the property, except `auto_renew` returns to false, `currency` returns
to `BRL` while a value remains, and `status` does not accept null. The body must contain at least one property.

| Property | Type and rules |
|---|---|
| `status` | `draft`, `active`, `expired`, or `terminated`; after creation, callers set only `draft` or `active` |
| `counterparty_name` | String or null; maximum 255 characters |
| `counterparty_taxpayer_id` | Valid CPF/CNPJ, formatted or unformatted, or null |
| `value` | Decimal from 0 to 9,999,999,999,999.99 with at most two decimal places, or null |
| `currency` | Three-letter ISO 4217 code or null |
| `start_date`, `end_date` | `YYYY-MM-DD` or null; end date cannot precede start date |
| `auto_renew` | Boolean |
| `renewal_term_months` | 1–600 or null; the server default is 12 |
| `notice_period_days` | 0–3650 or null |
| `owner_id` | Active workspace member ID or null |
| `metadata` | Up to 50 string values; keys are 1–40 letters, digits, `_`, `-`, or `.`, values at most 500 characters; null clears it |
| `external_references` | Up to 20 `{ "system": string, "id": string }` items; replaces the list; empty or null clears it |
| `parent_document_id` | Links this document as an instrument for a root contract; null unlinks a pending instrument |
| `relation_type` | `amendment`, `renewal`, or `termination`; required on the first instrument link |
| `updated_at` | Last-read contract or pending-link timestamp; a stale value returns 409 `ContractChanged` without writing |

With `parent_document_id`, the other supplied properties are the instrument's delta rather than terms of its
own. The delta applies to the root after that instrument document is certificated. Applied instruments are
read-only; `contracts.related(documentId)` returns the root and every instrument in its family.

`ContractRenewalPayload` starts the next term with an explicit later `end_date`, or with the current `term` so
the server advances by `renewal_term_months`. It can also replace or clear `value`; `updated_at` is the same
optional 409 precondition. `ContractTerminationPayload` carries an optional private `reason` of at most 500
characters and the same precondition. Mutating contract calls are sent once; renewal's term/date inputs make a
caller retry safe to recognize and refuse instead of advancing twice.

### Webhook subscription

`RegisterWebhookPayload` is normalized to all four required properties:

```json
{
  "events": ["document_ready", "signer_signed_document"],
  "is_active": true,
  "url": "https://example.com/webhooks/assinafy",
  "email": "owner@example.com"
}
```

`is_active` defaults to true when it is not set in the Java payload. A list of events, a URL, and an email
are required; an empty list stops deliveries. The subscription operations act on the account's oldest webhook endpoint.

### Webhook endpoint

`WebhookEndpointPayload` serves create and update. Unset properties are omitted, so an update changes only what
is set. Create requires `url`, `email`, and `events`. An empty `events` list keeps the endpoint
registered and stops its deliveries:

```json
{
  "url": "https://example.com/webhooks/assinafy",
  "email": "ops@example.com",
  "events": ["document_ready", "signer_signed_document"],
  "name": "ERP",
  "is_active": true,
  "signing_enabled": true
}
```

New or changed `url` values must be absolute HTTPS URLs that no other endpoint of the account uses. A stored
legacy HTTP URL remains valid for exact lookup and deletion. The API rejects private or reserved hosts and
does not follow delivery redirects. `is_active` defaults to
`true` and `signing_enabled` to `false` on create. Enabling signing generates a secret when the endpoint has
none and keeps the current one otherwise; disabling it discards the secret. A signed endpoint creation, or an update that enables
signing, returns `secret` once: store `endpoint.secret()` immediately, including with OAuth. List and view
responses, and other updates, omit it.
Only API keys and user sessions may retrieve it later. OAuth apps can rotate it with `webhooks:write`.
`WebhookEndpoint` keeps its original nine-argument constructor and the ten-argument creation-secret
constructor. The canonical record also exposes `resource`, `is_held`, and `held_since`.

### Notification preferences

Personal email preferences are unavailable to third-party OAuth apps.
`NotificationPreferences` is a partial update request and a complete response. The 16 keys are case-sensitive.

```json
{
  "DocumentCompleted": true,
  "SignerDeclined": true,
  "DocumentCancelled": true,
  "DocumentAboutToExpire": true,
  "DocumentExpired": true,
  "DocumentExpirationReset": true,
  "DocumentProcessingFailed": true,
  "TemplateProcessingFailed": true,
  "SignerWhatsappFailed": true,
  "SignerEmailFailed": true,
  "ContractRenewalNotice": true,
  "ContractExpiring": true,
  "ContractExpired": true,
  "ContractRenewed": true,
  "PlanLimitNear": true,
  "PlanLimitReached": true
}
```

`SignerEmailFailed` controls alerts when an invitation email cannot be delivered. It is also a workspace
policy event and has no corresponding push setting. The two plan switches control monthly email to Free workspace owners as they approach and reach
the document allowance. They are personal preferences and cannot be set in the workspace event map.


Contract refusals list each problem in `ApiException.getErrors()`:

| Field code | Meaning |
|---|---|
| `InvalidBody`, `UnknownField`, `NotSingleValue`, `Required`, `Invalid` | The body or a property has the wrong shape, or a required property is absent |
| `TooSmall`, `TooBig`, `TooLong`, `TooMany`, `TooManyDecimals`, `TooManyKeys` | A value exceeds the limits in the property table |
| `InvalidDate`, `DateTooEarly`, `DateTooLate`, `EndBeforeStart` | A date is malformed, out of range or out of order |
| `InvalidTaxpayerId`, `NotAMember` | The counterparty identifier or the contract owner is not valid |
| `InvalidKey`, `InvalidValue`, `NumberUnderDateKey`, `ListKeys`, `DuplicateReference` | A metadata entry or external reference is not accepted |
| `StatusNotSettable`, `CannotReturnToDraft` | Close a contract with `terminate`; `renew` reopens an expired contract, never a terminated one |
| `ExpiredNeedsPastEndDate`, `TerminatedNeedsEndDate` | New closed terms need a matching `end_date` |
| `UnsignableDocument`, `DocumentIsAmendment`, `DocumentHasOwnTerms` | The document cannot take these terms or this link |
| `ParentHasNoTerms`, `ParentTerminated`, `NoTermChanged`, `TermNotAllowed`, `AmendmentApplied` | The amendment link cannot be written as sent |
| `TermOrEndDateRequired`, `TermMismatch`, `ContractTerminated`, `EndDateRequired`, `EndDateNotAfterCurrent` | The renewal cannot proceed; `TermMismatch` means it already happened |
| `AlreadyTerminated` | The contract is already terminated |

## Query parameters

| Operation group | Supported query parameters |
|---|---|
| Paginated lists | `page`, `per-page` (default 20, maximum 50 unless the endpoint specifies otherwise) |
| Documents list | `status`, `method` (`virtual\|collect`), `search`, comma-separated tag IDs in `tags` (all IDs must match), `envelope_id`, `sort` (`name` or `updated_at`), pagination |
| Document search | Same filters and pagination as the document list, plus `expand=awaiting_certification` |
| Assignments list | `accountId` (set from the account override or client default), `sort`, `page`, `per-page` |
| Document activities | `sort=id` for oldest first, `sort=-id` for newest first (default), or `event`/`-event` by event name, `page`, `per-page`; use `activitiesPage` for metadata |
| Contracts list | `status` (comma-separated), `counterparty`, `search`, `end_date_from`, `end_date_to`, `ending_within_days`, `external_system`, `external_id`, `sort` (`end_date` or `updated_at`, prefixed with `-` for descending), `expand=document`, pagination |
| Fields list | `include_inactive`, `include_standard` |
| Signers list | `search`, `sort` (`full_name` or `updated_at`, prefix `-` for descending), pagination |
| Templates list | `search`, comma-separated `status` and `tags` (all tag IDs), `sort` (`name`, `updated_at`, prefix `-` for descending), `expand=default_document_tags`, pagination |
| Tags | `search`, `sort` (`name`, `created_at` or `updated_at`, prefix `-` for descending) and pagination on the workspace list. Use `expand` for usage and counts on any tag response |
| Signer document list and search | `search`, comma-separated `status`, `method`, `envelope_id`, `tags` (workspace only), `sort`, `page`, `per-page` |
| Workspace document | `expand=envelope_id,envelope` |
| Current signer document | `expand=envelope` |
| Team deletion | `team_id` (omitted, empty or a destination ID) |
| Account/user stats | `granularity=monthly\|daily` (monthly by default); `month=YYYY-MM` is required for daily |
| Tag delete | `force=true\|false` |
| Signing view | `has_accepted_terms=true\|false`, `expand=envelope,require_scroll_to_end`, `document_id` |
| Single and multiple signing | Optional `scrolled_to_end=true` for the whole submission |
| Signature upload | `type`, optional `reuse` |
| Webhook deletion by URL | `url` (required), matched exactly against the registered URL |
| Webhook endpoint list | Optional `url`, matched exactly against the registered URL |
| Webhook history (`ListDispatchesParams`) | `endpoint_id`, `event`, `delivered`, Unix timestamps `from`/`to`, `sort` (`created_at` or `delivered`, prefix `-` for descending, default `-created_at`), pagination |

## Response payload catalog

Properties marked nullable or contextual may be null or absent. Date/time strings are ISO 8601 unless noted.

| Java model / wire schema | Complete `data` properties |
|---|---|
| `WorkspaceAccount` / Account | `resource`, `id`, `name`, `primary_color?`, `secondary_color?`, `notification_sender_type` (`User\|Account`), `roles[]`, `require_mfa?`, `is_delete_allowed`, `limits?` (currently `webhook_endpoints`; detail only and forward-compatible), `signing_features?` (with `expand=signing_features`), `created_at` |
| `AccountLogo` | `mime_type` (string or null), `version` (integer), `updated_at` (ISO 8601 or null) |
| `AccountTheme` | `account_name`, `primary_color`, `secondary_color?`, `logo` |
| `User` | `id`, `language?`, `name`, `email`, `telephone?`, `government_id?`, `is_email_verified`, `has_accepted_terms`, `is_password_set` (`false` for a social-login-only account), `is_mfa_enabled`, `created_at`, `to_be_deleted_at?`, `accounts[]` (`WorkspaceAccount`, from `users.getSelf()` only) |
| `NotificationPreferences` | The 16 [email preference keys](#notification-preferences) |
| `DocumentStatsRow` | `period` (`YYYY-MM` or `YYYY-MM-DD`), `documents_uploaded`, `documents_sent`, `signature_requests`, `signature_requests_notification_email`, `signature_requests_notification_whatsapp`, `signature_requests_notification_bypass`, `signature_requests_verification_email`, `signature_requests_verification_whatsapp`, `signature_requests_verification_bypass`, `signature_requests_verification_digital_certificate`, `signature_requests_viewed`, `signature_requests_completed`, `documents_certified` |
| `Signer` | `resource`, `language?`, `id`, `full_name`, `email?`, `whatsapp_phone_number?`, `government_id?`, `has_accepted_terms`; contextual fields: `has_signature`, `has_initial`, `is_signature_reusable`, `verification_method`, `identity_verification_status?` (`Pending\|InReview\|Approved\|Declined\|Expired\|Abandoned`), `notification_methods[]`, `step`, `notified`, `completed`, `notification_history[]`, `role?`, `allow_handoff?` |
| `SignerWorkflow` | `role` (`signer` or `approver`), `handoff` (nullable `SignerReplacementPreview`) |
| `SignerReplacementPreview` | `documents[]` (ordered objects with `id`, `name`), `channels[]` (`Email` or `Whatsapp`), `credits` (decimal) |
| `IdentityVerificationStatus` | `can_start`, `status?`, `url?`, `expires_at?`, `completed_at?` |
| `IdentityVerificationSession` | `id`, `url`, `expires_at?` |
| `SignerIdentityReview` | `id`, `status`, `provider?`, `verification_method`, `reason_codes[]`, `evidence_available`, `expected?`, `document?`, `matches?`, `checks[]`, `images[]`, `ruleset_version?`, `evidence_sha256?`, `reviewed_by?`, `reviewed_at?`, `review_note?`, `completed_at?` |
| `SignerIdentityReview.Reason` | `code`, `description` |
| `SignerIdentityReview.Expected` | `name?`, `cpf?` |
| `SignerIdentityReview.IdentityDocument` | `type?`, `name?`, `cpf?` |
| `SignerIdentityReview.Matches` | `cpf?` (`boolean`), `name?` (similarity 0–1), `birth_date?` (`boolean`) |
| `SignerIdentityReview.Check` | `name`, `result` (`pass`, `review`, `skipped`, or a provider failure), `score?`, `reasons[]` |
| `SignerIdentityReview.Reviewer` | `id`, `name` |
| `AssignmentSignerNotification` | `event`, `status` (`sent\|delivered\|opened\|failed`), `error_code?` (`MailboxFull`, `AddressNotFound`, `AddressSuppressed`, `ContentRejected`, `MarkedAsSpam`, `NotOnWhatsapp`, `RecipientRestricted`, `NotSent` or `Unknown`), `error_message?`, `sent_at?`, `failed_at?`, `delivered_at?`, `opened_at?` |
| `Assignment` | `resource`, `id`, `document_id?` (null only after document deletion), `sender_email`, `method` (`virtual\|collect`), `expires_at?`, `message?`, `signers[]`, `copy_receivers[]` (`Signer` objects), `items[]`, `summary`, `signing_urls[]`, `hide_signers?`, `hide_signer_count?` (present only when true), `created_at` |
| `AssignmentItem` | `id`, `page?`, `signer?` (null once the contact is deleted), `field?`, `field_name?`, `display_settings?` (typed `Object`: a JSON object, or `[]`, empty text or null for an item with no place on a page), `value?` (text for most fields, a number or boolean when signed as one, and possibly a list or object for `signature` and `initial`), `completed` |
| `AssignmentSummary` | `signer_count`, `completed_count`, `signers[]` |
| `SigningUrl` | `signer_id`, `url`, `embedded?` |
| `CostEstimate` | `documents`, `credits`, `needs_extra_document`, `extra_document_cost`, `total_credits`, `breakdown[]`, `document_balance`, `credit_balance`, `has_sufficient_resources`, `blocking_reason?`, `message?` |
| `CostEstimateBreakdownItem` | `code`, `name`, `cost`, `quantity`, `unit_cost` |
| `ResendResult` | `is_sent`, `document_id`, `signer_id` |
| `ResendCostEstimate` | Documented `CostEstimate` fields; also accepts compact `total`, `breakdown[]` (`code`, `name`, `cost`), `credit_balance`, `has_sufficient_credits` |
| `WhatsappNotification` | `sent_at` (ISO 8601 on the wire; `getSentAt()` returns Unix seconds), `header`, `body`, `buttons[]` (`text`), `phone_number`, `signer_id` |
| `DocumentDetails` / Document | `resource`, `id`, `account_id`, `template_id?`, `team_id?`, `name`, `status`, `artifacts`, `is_closed`, `signing_url`, `verification_code?`, `verification_url?`, `has_contract?` (workspace detail with contract tracking only), `decline_reason?`, `declined_by?`, `tags[]`, `assignment?`, `pages[]`, `created_at`, `updated_at`; signer list with a code adds `is_readable?`. Public/signer contexts can add `page_count`, `created_by`, `current_signer`, `download_url`, `download_final_url`, `activities`; `is_signer_access_closed`, `certified_copy`, `require_scroll_to_end?` (open signing view only); expansions `envelope_id`, `envelope` |
| `DocumentListItem` | `resource`, `id`, `account_id`, `template_id?`, `team_id?`, `name`, `status`, `artifacts`, `is_closed`, `signing_url`, `verification_code?`, `verification_url?`, `decline_reason?`, `declined_by?`, `tags[]`, `assignment?`, `pages[]`, `created_at`, `updated_at`; lightweight search can add `awaiting_certification?` and omit expanded relationships |
| `DocumentArtifacts` | URL map keyed by `original`, `certificated`, `certificate-page`, `pades`, `bundle`, and contextual `thumbnail` |
| `DocumentPage` | `id`, `number`, `height`, `width`, `download_url` |
| `DocumentStatus` | `code`, `deletable` |
| `DocumentVerification` | `hash`, `id?`, `agreement_code?` (printed on the document certificate), `status?`, `page_count?` (string), `signer_count?` (string), `completed_count?` (both null with `hide_signer_count`), `completed_at?`, `verified_at`, `is_valid`, `message`, `certificated_at?`, `erased_at?` (ISO 8601) |
| `DocumentActivity` | `id`, `event`, `message`, `payload?`, `origin?`, `created_at`. `payload` is typed `Object` because its shape varies by event — a JSON object for most events, a JSON array for others such as `document_prepared`. `origin` is a JSON object of `ip`, `user-agent` and, when known, `location` (any of `city`, `region`, `region_code`, `postal_code`, `country`, `continent`, `latitude`, `longitude`, `timezone`, `metro_code`, all text), and is null for server-generated events, `document_id` and `document_name` on envelope activity pages |
| `DocumentContract` | `resource`, `document_id`, `status`, `counterparty_name?`, `counterparty_taxpayer_id?`, `value?`, `currency?`, `start_date?`, `end_date?`, `auto_renew`, `renewal_term_months?`, `notice_period_days?`, `term`, `owner_id?`, `metadata?`, `external_references[]`, `document?` (with `expand=document`), `amendments[]` (single/related reads), `created_at`, `updated_at` |
| `DocumentContractAmendment` | `resource`, `document_id`, `document_name`, `parent_document_id`, `relation_type`, `number?`, `status`, `document_status`, `apply_error?`, `currency?`, `terms?`, `changes?` (each field as `{from,to}`), `applied_at?`, `created_at`, `updated_at` |
| `ContractExternalReference` | `system`, `id` |
| `FieldDefinition` | `resource?`, `id`, `name`, `type`, `choices[]?`, `display?`, `regex?`, `is_pre_defined`, `is_active`, `is_required`, `is_standard`, `is_read_only`, `is_visible` |
| `FieldTypeInfo` | `type`, `name` |
| `FieldValidationResult` | Single: `type`, `success`, `error_message`; multiple also includes `field_id` |
| `Tag` | `resource?`, `id`, `name`, `color?`, `created_at`, `updated_at`, `in_use?` (boolean), `documents_count?`, `templates_count?`, `default_for_templates_count?` (integers) |
| `TemplateDetails` / Template | `resource`, `id`, `team_id?`, `name`, `document_name?`, `message?`, `status`, `pages[]`, `roles[]`, `tags[]`, `default_document_tags[]`, `created_at`, `updated_at`; SDK also reads contextual `account_id` |
| `TemplateListItem` | `resource`, `id`, `account_id?`, `team_id?`, `name`, `document_name?`, `message?`, `status`, `pages[]`, `roles[]`, `tags[]`, `default_document_tags[]?` (with `expand=default_document_tags`), `created_at`, `updated_at` |
| `SendTokenResult` | `document` (`resource`, `id`, `name`, `page_count`, `created_by`), `channel`, `recipient` |
| `TemplatePage` | `id`, `number`, `height`, `width`, `download_url`, `fields[]` |
| `TemplateFieldPlacement` | `id`, `field_id`, `role_id`, `label`, `display_settings`, `created_at`, `updated_at` |
| `TemplateRole` | `id`, `name`, `assignment_type`, `created_at`, `updated_at` |
| `WebhookSubscription` | `events[]`, `is_active`, `is_held`, `held_since?` (Unix seconds), `url?`, `email?`, `updated_at?` |
| `WebhookEndpoint` | `resource`, `id`, `name?`, `url`, `email`, `events[]`, `is_active`, `is_held`, `held_since?` (Unix seconds), `signing_enabled`, `created_at`, `updated_at`, `secret?` (only when generated on create/update) |
| Webhook endpoint secret | `{ "secret": "whsec_..." }`; the SDK returns the string |
| `WebhookEvent` | Webhook delivery body; see [Webhook deliveries](#webhook-deliveries) |
| `WebhookDispatch` | `resource`, `id`, `event`, `activity_id`, `endpoint?`, `endpoint_id?`, `payload?`, `delivered`, `webhook_id?`, `attempt?`, `kind` (`scheduled\|probe\|manual`), `will_retry`, `http_status?`, `response_body?`, `error?`, `created_at`, `updated_at`, `duration_ms?` |
| `WebhookEventTypeInfo` | `id`, `description` |
| `AcceptTermsResponse` | `full_name`, `email`, `has_accepted_terms`; an empty `data` returns null |
| `VerifyEmailResponse` | Optional response fields `message`, `access_token`; the documented success payload has no data, so the Java return may be null |
| `PaginationMeta` | `current_page`, `per_page`, `total`, `last_page` (built from response headers, not envelope `data`) |
| `OAuthTokens` | `access_token`, `token_type` (`Bearer`), `expires_in` (seconds), `refresh_token?` (only with `offline_access`; a refresh always returns a new one), `scope` (space-separated, never contains `offline_access`), `id_token?` (only with `openid`), `issued_token_type?` (RFC 8693 token type URI, when supplied) |
| `OAuthUserInfo` | `sub`, `name?` (needs `profile`), `email?` and `email_verified?` (need `email`) |
| `OAuthProtectedResource` | `resource`, `authorization_servers[]`, `scopes_supported[]`, `bearer_methods_supported[]` |

`Patterns.EMAIL` is the shared basic email-validation pattern used by resource boundaries and request models.

The three OAuth response models above are **not** envelope payloads. RFC 6749, OIDC Core, and RFC 8615 each
require a flat object, so those endpoints answer with the object itself and the SDK deserializes it directly.

`ResendCostEstimate` extends `CostEstimate`. `getTotal()` falls back to `total_credits`, and
`getHasSufficientCredits()` falls back to `has_sufficient_resources`, so both accepted response forms remain
fully readable.

Statistics include zero counts for periods with no activity. A request has one verification method but
can count toward more than one notification channel. The SDK reads the optional bypass counters when supplied.
Account statistics require visibility across every team. Personal statistics exclude workspaces where the
user lacks that visibility. OAuth applications can read only workspace statistics with `account:read`.

Webhook history exposes `payload` and `response_body` only to owners. The server keeps up to 2,000 bytes
of `response_body`; a longer one ends in `... (truncated)`. For email invitations completed through a signed-in Assinafy account, a separate
`signer_email_verified` event may never arrive. Use `signer_signed_document` to track completion.

## Official operation matrix

Every JSON response named below is the unwrapped `data` value. `void` means the SDK validates the success
envelope and intentionally ignores its data. Status lists contain the documented success code followed by
documented error codes; the platform may additionally return global transport statuses such as 403, 415, or
429.

### Accounts — 10 operations

`accounts.update(new AccountPayload().setRequireMfa(true))` requires MFA for members signing in to
Assinafy apps. It does not affect API keys or third-party OAuth tokens. The owner must already use MFA
to enable the policy (409 `OwnerMfaRequired`). False disables the policy and null omits the field.
Read the result with `WorkspaceAccount.getRequireMfa()`.

| Operation | SDK method | Request | Return | Statuses |
|---|---|---|---|---|
| **GET** `/accounts` | `accounts.list()` | — | `List<WorkspaceAccount>` | 200, 401, 403, 500 |
| **POST** `/accounts` | `accounts.create(payload[, idempotencyKey])` | `AccountPayload`; optional `Idempotency-Key` header | `WorkspaceAccount` | 200, 400, 401, 403, 404, 409, 500 |
| **GET** `/accounts/{accountId}` | `accounts.get([params,] accountId)` or `get()` | Optional `expand=signing_features` | `WorkspaceAccount` | 200, 401, 403, 404, 500 |
| **PUT** `/accounts/{accountId}` | `accounts.update(payload[, accountId])` | `AccountPayload` | `WorkspaceAccount` | 200, 400, 401, 403, 404, 409, 500 |
| **DELETE** `/accounts/{accountId}` | `accounts.delete(force[, accountId])` | Account delete | `void` | 200, 400, 401, 403, 404, 500 |
| **GET** `/accounts/{accountId}/theme` | `accounts.getTheme([accountId])` | — | `AccountTheme` | 200, 401, 403, 404, 500 |
| **GET** `/accounts/{accountId}/logo` | `accounts.downloadLogo([accountId])` | — | Raw `byte[]` | 200, 401, 403, 404, 500 |
| **POST** `/accounts/{accountId}/logo` | `accounts.uploadLogoWithMetadata(bytes, fileName[, accountId])` / `accounts.uploadLogo(...)` | Multipart `file` | `AccountLogo` / `void` | 200, 400, 401, 403, 404, 500 |
| **DELETE** `/accounts/{accountId}/logo` | `accounts.deleteLogo([accountId])` | — | `void` | 200, 401, 403, 404, 500 |
| **GET** `/accounts/{accountId}/stats` | `accounts.stats([params][, accountId])` | Stats query | `List<DocumentStatsRow>` | 200, 400, 401, 403, 404, 500 |

### Document retention

An owner uses an API key or user session. Third-party OAuth tokens receive 403. Setting a period, reading
the setting, inspecting a document and keeping it require a paid-up Pro or Enterprise plan or an Enterprise
contract. A plan refusal returns 403 `PlanRestricted`. Owners can list and restore hidden documents on any plan.

| Operation | SDK method | Request | Return | Statuses |
|---|---|---|---|---|
| **GET** `/accounts/{accountId}/document-retention` | `accounts.getDocumentRetention([accountId])` | — | `DocumentRetentionSetting` | 200, 401, 403, 404, 500 |
| **PUT** `/accounts/{accountId}/document-retention` | `accounts.setDocumentRetention(period[, accountId])` | `DocumentRetentionSetting` | `DocumentRetentionSetting` | 200, 400, 401, 403, 404, 500 |
| **GET** `/documents/{documentId}/retention` | `documents.getRetention(documentId)` | — | `DocumentRetention` | 200, 401, 403, 404, 500 |
| **PUT** `/documents/{documentId}/retention/keep` | `documents.keep(documentId)` | Empty body | `DocumentRetention` | 200, 401, 403, 404, 500 |
| **GET** `/accounts/{accountId}/document-retention/hidden` | `accounts.listHiddenDocuments([params][, accountId])` | `page`, `per-page` (default 20, max 100) | `PaginatedResult<HiddenDocument>` | 200, 401, 403, 404, 500 |
| **PUT** `/accounts/{accountId}/document-retention/hidden/{documentId}/restore` | `accounts.restoreHiddenDocument(documentId[, accountId])` | Empty body | `DocumentRetention` | 200, 401, 403, 404, 410, 500 |

| Model | Complete fields |
|---|---|
| `DocumentRetentionSetting` | Required `period` with value `"P3M"`, `"P6M"`, `"P12M"`, `"P24M"`, `"P60M"` or JSON `null` (off, the default) |
| `DocumentRetention` | `deletes_on` (YYYY-MM-DD or null when no hiding is announced), `kept` (boolean) |
| `HiddenDocument` | `id` (string), `name` (string or null), `hidden_on`, `erases_on` (YYYY-MM-DD) |

The period applies to existing and future signed, declined, cancelled and expired documents. Count calendar
months from completion, clamping to month end, then hide the next day at the earliest. An owner must first
receive seven days' notice. Assinafy announces up to 100 documents per day. Drafts, outstanding signatures,
identity reviews, unfinished or failed certification, open envelopes, tracked contracts and their instruments,
and documents an owner kept are exempt. Changing or disabling the period withdraws outstanding notices.

**Hidden documents still proceed to erasure after 30 days even if you disable retention.** Owners can restore
them before erasure starts. Restoration permanently exempts the restored document and preserves its team.
Restoring a visible document does nothing. A member-deleted document returns 404. Erasure in progress returns
410. Loss of plan eligibility suspends erasure until eligibility returns, when overdue erasures can run immediately.
Hidden documents still count for team and signer deletion restrictions.

When a fully signed document is hidden, invited email signers receive a link valid until erasure. After erasure,
copy requests, downloads and resends can return 410. Hash verification can still report authenticity and
`erased_at` after the files and personal details are gone. See [examples](EXAMPLES.md#document-retention).

### Assignments — 12 operations

| Operation | SDK method | Request | Return | Statuses |
|---|---|---|---|---|
| **GET** `/assignments` | `assignments.list([params][, accountId])` | Pagination + `accountId` | `PaginatedResult<Assignment>` | 200, 400, 401, 403, 404, 500 |
| **POST** `/documents/{documentId}/assignments` | `assignments.create(documentId, payload[, idempotencyKey])` | [Assignment create](#assignment-create-and-estimate), optional `Idempotency-Key` header | `Assignment` | 200, 400, 401, 403, 404, 409, 429, 500, 503 |
| **POST** `/documents/{documentId}/assignments/estimate-cost` | `assignments.estimateCost(documentId, payload)` | Assignment estimate | `CostEstimate` | 200, 400, 401, 403, 404, 500 |
| **GET** `/documents/{documentId}/signers/{signerId}/replacement` | `assignments.previewReplacement(documentId, signerId)` | — | `SignerReplacementPreview` | 200, 401, 403, 404, 409, 500 |
| **POST** `/documents/{documentId}/signers/{signerId}/replacement` | `assignments.replaceSigner(documentId, signerId, documentIds, replacementSignerId, reason, maxTotalCredits)` | [Replacement](#approvals-handoffs-and-replacements) | `void` | 200, 400, 401, 403, 404, 409, 500 |
| **PUT** `/documents/{documentId}/assignments/{assignmentId}/signers/{signerId}/resend` | `assignments.resendNotification(documentId, assignmentId, signerId)` | — | `ResendResult` | 200, 400, 401, 403, 404, 429, 500, 503 |
| **POST** `/documents/{documentId}/assignments/{assignmentId}/signers/{signerId}/estimate-resend-cost` | `assignments.estimateResendCost(documentId, assignmentId, signerId)` | — | `ResendCostEstimate` | 200, 401, 403, 404, 500 |
| **PUT** `/documents/{documentId}/assignments/{assignmentId}/reset-expiration` | `assignments.resetExpiration(documentId, assignmentId, expiresAt)` | Assignment expiration | `Assignment` | 200, 400, 401, 403, 404, 500, 503 |
| **GET** `/documents/{documentId}/assignments/{assignmentId}/whatsapp-notifications` | `assignments.whatsappNotifications(documentId, assignmentId)` | — | `List<WhatsappNotification>` | 200, 401, 403, 404, 500 |
| **GET** `/documents/{documentId}/assignments/{assignmentId}/signers/{signerId}/identity-verification` | `assignments.getIdentityVerification(documentId, assignmentId, signerId)` | — | `SignerIdentityReview` | 200, 401, 403, 404, 500 |
| **GET** `/documents/{documentId}/assignments/{assignmentId}/signers/{signerId}/identity-verification/images/{name}` | `assignments.downloadIdentityVerificationImage(documentId, assignmentId, signerId, name)` | Evidence image name | Raw `byte[]` | 200, 401, 403, 404, 500 |
| **POST** `/documents/{documentId}/assignments/{assignmentId}/signers/{signerId}/identity-verification/review` | `assignments.reviewIdentityVerification(documentId, assignmentId, signerId, decision, note)` | Biometric review decision | `SignerIdentityReview` | 200, 400, 401, 403, 404, 500 |

### Contracts — 6 operations

| Operation | SDK method | Request | Return | Statuses |
|---|---|---|---|---|
| **GET** `/accounts/{accountId}/contracts` | `contracts.list([params][, accountId])` | Contract-list query | `PaginatedResult<DocumentContract>` | 200, 400, 401, 403, 404, 500 |
| **GET** `/accounts/{accountId}/documents/{documentId}/contract` | `contracts.get(documentId[, accountId])` | — | `DocumentContractResult` (`DocumentContract` or `DocumentContractAmendment`) | 200, 401, 403, 404, 500 |
| **PUT** `/accounts/{accountId}/documents/{documentId}/contract` | `contracts.set(documentId, input[, accountId])` | `DocumentContractInput` | `DocumentContractResult` | 200, 400, 401, 403, 404, 409, 500 |
| **GET** `/accounts/{accountId}/documents/{documentId}/contract/related` | `contracts.related(documentId[, accountId])` or `related(documentId, params, accountId)` | Optional `expand=document` | Root `DocumentContract` with `amendments[]` | 200, 401, 403, 404, 500 |
| **POST** `/accounts/{accountId}/documents/{documentId}/contract/renew` | `contracts.renew(documentId, payload[, accountId])` | `ContractRenewalPayload` with `term` or `end_date` | `DocumentContract` | 200, 400, 401, 403, 404, 409, 500 |
| **POST** `/accounts/{accountId}/documents/{documentId}/contract/terminate` | `contracts.terminate(documentId[, payload][, accountId])` | Optional `ContractTerminationPayload` | `DocumentContract` | 200, 400, 401, 403, 404, 409, 500 |

### Documents — 19 operations

| Operation | SDK method | Request | Return | Statuses |
|---|---|---|---|---|
| **GET** `/accounts/{accountId}/documents` | `documents.list([params][, accountId])` | Document-list query | `PaginatedResult<DocumentListItem>` | 200, 400, 401, 403, 404, 500 |
| **POST** `/accounts/{accountId}/documents` | `documents.upload(file[, accountId])` / `upload(bytes, fileName[, accountId])`. For team filing, pass `teamId, accountId` as the last two arguments, or `teamId, idempotencyKey, accountId` with a key | Multipart `file` (PDF, DOC, DOCX or ODT) and optional `team_id`; optional `Idempotency-Key` header | `DocumentDetails` | 200, 400, 401, 403, 404, 409, 415, 500 |
| **GET** `/accounts/{accountId}/documents/search` | `documents.search(params[, accountId])` | Document-search query | `PaginatedResult<DocumentListItem>` | 200, 400, 401, 403, 404, 500 |
| **GET** `/documents/statuses` | `documents.statuses()` | — | `List<DocumentStatus>` | 200, 401, 403, 500 |
| **GET** `/documents/{documentId}` | `documents.details(documentId[, params])` / `get(documentId)` / `detailsAsSigner(documentId, code)` | Optional workspace `expand=envelope_id,envelope` or signer code | `DocumentDetails` | 200, 400, 401, 403, 404, 410, 500 |
| **DELETE** `/documents/{documentId}` | `documents.delete(documentId[, unassignedOnly])` | Optional `unassigned_only=true\|false` | `void` | 200, 400, 401, 403, 404, 409, 500 |
| **PUT** `/documents/{documentId}/cancel` | `documents.cancel(documentId)` | — | `DocumentDetails` (status `rejected_by_user`) | 200, 400, 401, 403, 404, 409, 500 |
| **PATCH** `/documents/{documentId}` | `documents.rename(documentId, name)` | Document rename | `DocumentDetails` | 200, 400, 401, 403, 404, 500 |
| **GET** `/documents/{documentId}/download/{artifactName}` | `documents.download(documentId[, artifactName])` / `downloadOriginalAsSigner(documentId, code)` | Artifact path value, `original` only for signer code | Raw `byte[]` | 200, 400, 401, 403, 404, 410, 500 |
| **GET** `/documents/{documentSignatureHash}/verify` | `documents.verify(hash)` | — | `DocumentVerification` | 200, 500 |
| **GET** `/documents/{documentId}/activities` | `documents.activities(documentId[, sort])` (first page); `documents.activitiesPage(documentId, params)` | Optional `sort=id\|-id\|event\|-event`, `page`, `per-page` (max 50) | `List<DocumentActivity>` / `PaginatedResult<DocumentActivity>` | 200, 401, 403, 404, 500 |
| **GET** `/documents/{documentId}/thumbnail` | `documents.thumbnail(documentId[, artifact])` / `thumbnailAsSigner(documentId, code)` | Optional workspace `artifact=certificated` or signer code | Raw `byte[]` | 200, 304, 400, 401, 403, 404, 410, 500, 503 |
| **GET** `/documents/{documentId}/pages/{pageId}/download` | `documents.downloadPage(documentId, pageId[, artifact])` / `downloadPageAsSigner(documentId, pageId, code)` | Optional workspace `artifact=certificated` or signer code | Raw `byte[]` | 200, 304, 400, 401, 403, 404, 410, 500, 503 |
| **GET** `/accounts/{accountId}/documents/{documentId}/tags` | `documents.listTags(documentId[, accountId])` or `listTags(documentId, params, accountId)` | Optional `expand` | `List<Tag>` | 200, 401, 403, 404, 500 |
| **PUT** `/accounts/{accountId}/documents/{documentId}/tags` | `documents.replaceTags(documentId, tags[, accountId])` or `replaceTags(documentId, tags, params, accountId)` | Tag names and optional `expand` | `List<Tag>` | 200, 400, 401, 403, 404, 409, 500 |
| **POST** `/accounts/{accountId}/documents/{documentId}/tags` | `documents.appendTags(documentId, tags[, accountId])` or `appendTags(documentId, tags, params, accountId)` | Tag names and optional `expand` | `List<Tag>` | 200, 400, 401, 403, 404, 409, 500 |
| **DELETE** `/accounts/{accountId}/documents/{documentId}/tags/{tagId}` | `documents.detachTag(documentId, tagId[, accountId])` | — | `boolean` (`detached`) | 200, 401, 403, 404, 500 |
| **POST** `/accounts/{accountId}/templates/{templateId}/documents` | `documents.createFromTemplate(templateId, signers[, options][, accountId])` | Document from template | `DocumentDetails` | 200, 400, 401, 403, 404, 409, 429, 500, 503 |
| **POST** `/accounts/{accountId}/templates/{templateId}/documents/estimate-cost` | `documents.estimateCostFromTemplate(templateId, signers[, accountId])` or `estimateCostFromTemplate(templateId, signers, options, accountId)` | [Template estimate](#document-from-template) | `CostEstimate` | 200, 400, 401, 403, 404, 500 |

### Fields — 8 operations

| Operation | SDK method | Request | Return | Statuses |
|---|---|---|---|---|
| **GET** `/accounts/{accountId}/fields` | `fields.list([params][, accountId])` | Field-list query | `PaginatedResult<FieldDefinition>` | 200, 401, 403, 404, 500 |
| **POST** `/accounts/{accountId}/fields` | `fields.create(payload[, accountId])` or `create(payload, idempotencyKey, accountId)` | `CreateFieldPayload`; optional `Idempotency-Key` header | `FieldDefinition` | 200, 400, 401, 403, 404, 409, 500 |
| **GET** `/accounts/{accountId}/fields/{fieldId}` | `fields.get(fieldId[, accountId])` | — | `FieldDefinition` | 200, 401, 403, 404, 500 |
| **PUT** `/accounts/{accountId}/fields/{fieldId}` | `fields.update(fieldId, payload[, accountId])` | `UpdateFieldPayload` | `FieldDefinition` | 200, 400, 401, 403, 404, 500 |
| **DELETE** `/accounts/{accountId}/fields/{fieldId}` | `fields.delete(fieldId[, accountId])` | — | `void` | 200, 400, 401, 403, 404, 500 |
| **POST** `/accounts/{accountId}/fields/{fieldId}/validate` | `fields.validateAsWorkspace(fieldId, value[, accountId])`; signer form `fields.validate(fieldId, value, signerAccessCode[, accountId])` | Single validation | `FieldValidationResult` | 200, 400, 401, 403, 404, 410, 500 |
| **POST** `/accounts/{accountId}/fields/validate-multiple` | `fields.validateMultipleAsWorkspace(values[, accountId])`; signer form `fields.validateMultiple(values, signerAccessCode[, accountId])` | `FieldValidationPayload[]` | `List<FieldValidationResult>` | 200, 400, 401, 403, 404, 410, 500 |
| **GET** `/field-types` | `fields.listTypes()` | — | `List<FieldTypeInfo>` | 200, 401, 403, 500 |

### OAuth — 4 operations

| Operation | SDK method | Request | Return | Statuses |
|---|---|---|---|---|
| **POST** `/oauth/token` (`authorization_code`) | `oauth.exchangeAuthorizationCode(clientId, clientSecret, code, redirectUri, codeVerifier[, resource])` | OAuth token exchange | `OAuthTokens` | 200, 400, 401, 429, 500 |
| **POST** `/oauth/token` (`refresh_token`) | `oauth.refreshToken(clientId, clientSecret, refreshToken)` | OAuth token refresh | `OAuthTokens` | 200, 400, 401, 429, 500 |
| **POST** `/oauth/revoke` | `oauth.revoke(clientId, clientSecret, token[, tokenTypeHint])` | OAuth token revocation | `void` | 200, 400, 401, 500 |
| **GET** `/oauth/userinfo` | `oauth.userInfo()` | — | `OAuthUserInfo` | 200, 401, 403, 500 |
| **GET** `/.well-known/oauth-protected-resource` | `oauth.protectedResourceMetadata()` | — | `OAuthProtectedResource` | 200, 500 |

The metadata document is served at the API host root rather than under `/v1`, and the SDK derives that URL from
the configured base URL. `POST /oauth/token` is one documented operation with two grant types, which is why
five SDK methods cover four operations. Every one of them is public except `userinfo`, which reads the client's
bearer token. Revocation answers 200 for any token outcome — revoked, already revoked, unknown, or malformed —
so it cannot be used to probe whether a token exists; only failed client authentication answers 401. Revoke the
refresh token saved most recently: every refresh retires the one it was sent, and revoking a retired one also
answers 200 while the connection stays active.

### Signers — 5 operations

| Operation | SDK method | Request | Return | Statuses |
|---|---|---|---|---|
| **GET** `/accounts/{accountId}/signers` | `signers.list([params][, accountId])` | `search`, pagination | `PaginatedResult<Signer>` | 200, 400, 401, 403, 404, 500 |
| **POST** `/accounts/{accountId}/signers` | `signers.create(payload[, accountId])` or `create(payload, idempotencyKey, accountId)` | `CreateSignerPayload`; optional `Idempotency-Key` header | `Signer` | 200, 400, 401, 403, 404, 409, 500 |
| **GET** `/accounts/{accountId}/signers/{signerId}` | `signers.get(signerId[, accountId])` | — | `Signer` | 200, 401, 403, 404, 500 |
| **PUT** `/accounts/{accountId}/signers/{signerId}` | `signers.update(signerId, payload[, accountId])` | `UpdateSignerPayload` | `Signer` | 200, 400, 401, 403, 404, 500 |
| **DELETE** `/accounts/{accountId}/signers/{signerId}` | `signers.delete(signerId[, accountId])` | — | `void` | 200, 400, 401, 403, 404, 500 |

`signers.create` always sends the documented POST. Use `signers.findOrCreate` only when exact-email reuse is the
intended application policy; it does not update an existing signer.

### Signing — 23 operations

| Operation | SDK method | Request | Return | Statuses |
|---|---|---|---|---|
| **GET** `/public/documents/{documentId}` | `documents.getPublic(documentId)` | — | Public `DocumentDetails` | 200, 404, 500 |
| **PUT** `/public/documents/{documentId}/send-token` | `documents.sendTokenByEmail(documentId, recipient)`; `documents.sendToken(documentId, recipient, "email")` returns `void` | Public token | `SendTokenResult` | 200, 400, 404, 429, 500 |
| **GET** `/signers/self` | `signerSelf.getSelf(signerAccessCode)` | Signer access code | `Signer` | 200, 400, 401, 403, 410, 500 |
| **GET** `/signers/workflow` | `signerSelf.getWorkflow(code)` | Signer access code | `SignerWorkflow` | 200, 400, 401, 410, 500 |
| **POST** `/signers/approve` | `signerSelf.approve(code, scrolledToEnd)` | Signer access code and `{"scrolled_to_end":boolean}` | `void` | 200, 400, 401, 409, 410, 500 |
| **POST** `/signers/handoff` | `signerSelf.handoff(code, documentIds, recipient, reason)` | Signer access code and [handoff](#approvals-handoffs-and-replacements) | `void` | 200, 400, 401, 403, 409, 410, 500 |
| **GET** `/signers/identity-verification` | `signerSelf.getIdentityVerification(signerAccessCode)` | Signer access code | `IdentityVerificationStatus` | 200, 400, 401, 410, 500 |
| **POST** `/signers/identity-verification` | `signerSelf.startIdentityVerification(signerAccessCode, consent)` | Biometric session start + signer access code | `IdentityVerificationSession` | 200, 400, 401, 410, 500 |
| **GET** `/signers/{signerId}/document` | `signerSelf.getCurrentDocument(signerId, signerAccessCode[, expand])` | Signer access code, optional `expand=envelope` | `DocumentDetails` | 200, 400, 401, 404, 500 |
| **GET** `/sign` | `signerSelf.getSign(signerAccessCode[, hasAcceptedTerms[, expand, documentId]])` | Signer access code; optional flag, `expand=envelope,require_scroll_to_end`, `document_id` | `DocumentDetails` | 200, 400, 401, 404, 409, 500 |
| **POST** `/documents/{documentId}/assignments/{assignmentId}` | `assignments.signEntries(documentId, assignmentId, signerAccessCode, entries[, scrolledToEnd])` / `sign(...)` | Collect entries; `[]` for a virtual assignment (an empty list or null) | `void` | 200, 400, 401, 403, 404, 409, 410, 500 |
| **PUT** `/documents/{documentId}/assignments/{assignmentId}/reject` | `assignments.decline(documentId, assignmentId, signerAccessCode, reason)` | Assignment decline | `void` | 200, 400, 401, 403, 404, 409, 410, 500 |
| **PUT** `/signers/documents/sign-multiple` | `signerSelf.signMultiple(signerAccessCode, documentIds[, scrolledToEnd])` | Multi-sign | `void` | 200, 400, 401, 403, 404, 409, 410, 500 |
| **PUT** `/signers/documents/decline-multiple` | `signerSelf.declineMultiple(signerAccessCode, documentIds, reason)` | Multi-decline | `void` | 200, 400, 401, 403, 404, 409, 410, 500 |
| **POST** `/verify` | `signerSelf.verifyEmail(code, signerAccessCode)` / `verifyWhatsapp(...)` | Signer verification | `VerifyEmailResponse` or null for `data: []` | 200, 400, 401, 409 (contact changed or signer replaced), 410, 429, 500 |
| **PUT** `/documents/{documentId}/signers/confirm-data` | `signerSelf.confirmSignerData(documentId, signerAccessCode, payload)` | `ConfirmSignerDataPayload` | `Signer` or null for `data: []` | 200, 400, 401, 404, 410, 500 |
| **PUT** `/signers/accept-terms` | `signerSelf.acceptTerms(signerAccessCode)` | Signer access code | `AcceptTermsResponse` or null | 200, 400, 401, 410, 500 |
| **PUT** `/signers/stop-reminders` | `signerSelf.stopReminders(signerAccessCode)` | Signer access code; no body | void | 200, 400, 401, 410, 500 |
| **POST** `/signature` | `signerSelf.uploadSignature(signerAccessCode, bytes, type[, reuse])` | Raw PNG or JPEG + query | `void` | 200, 400, 401, 403, 410, 500 |
| **GET** `/signature/{signatureType}` | `signerSelf.downloadSignature(signerAccessCode, type)` | Signer access code | Raw `byte[]` | 200, 400, 401, 404, 410, 500 |
| **GET** `/signers/{signerId}/documents` | `signerSelf.listDocuments(signerId, signerAccessCode[, params])`; workspace form `signerSelf.listDocumentsAsWorkspace(signerId, params)` | [Signer document filters](#query-parameters) and pagination | `PaginatedResult<DocumentDetails>` | 200, 400, 401, 403, 404, 410, 500 |
| **GET** `/signers/{signerId}/documents/search` | `signerSelf.searchDocuments(signerId, code, search[, envelopeId])` or `searchDocumentsPage(signerId, code, params)` / `searchDocumentsAsWorkspace(signerId, search[, envelopeId])` or `searchDocumentsPageAsWorkspace(signerId, params)` | [Signer document filters](#query-parameters) and pagination | `PaginatedResult<DocumentDetails>` | 200, 400, 401, 403, 404, 410, 500 |
| **GET** `/signers/{signerId}/documents/{documentId}/download/{artifactName}` | `signerSelf.downloadDocument(signerId, documentId, "original", signerAccessCode)` | `signer-access-code` query; `original` only | Raw `byte[]` | 200, 302, 400, 401, 403, 404, 410, 500 |

### Tags — 4 operations

| Operation | SDK method | Request | Return | Statuses |
|---|---|---|---|---|
| **GET** `/accounts/{accountId}/tags` | `tags.list([params][, accountId])` | `search`, `sort`, `expand`, pagination | `PaginatedResult<Tag>` | 200, 400, 401, 403, 404, 500 |
| **POST** `/accounts/{accountId}/tags` | `tags.create(payload[, accountId])`, `create(payload, params, accountId)` or `create(payload, params, idempotencyKey, accountId)` | `CreateTagPayload`, optional `expand`; optional `Idempotency-Key` header | `Tag` | 200, 400, 401, 403, 404, 409, 500 |
| **PUT** `/accounts/{accountId}/tags/{tagId}` | `tags.update(tagId, payload[, accountId])` or `update(tagId, payload, params, accountId)` | `UpdateTagPayload`, optional `expand` | `Tag` | 200, 400, 401, 403, 404, 409, 500 |
| **DELETE** `/accounts/{accountId}/tags/{tagId}` | `tags.delete(tagId[, force[, accountId]])` | `force` query | `boolean` (`deleted`) | 200, 401, 403, 404, 409, 500 |

### Templates — 1 operation

| Operation | SDK method | Request | Return | Statuses |
|---|---|---|---|---|
| **GET** `/accounts/{accountId}/templates` | `templates.list([params][, accountId])` | `search`, `status`, `tags`, `sort`, `expand`, pagination | `PaginatedResult<TemplateListItem>` | 200, 400, 401, 403, 404, 500 |

Filter by `New`, `Uploading`, `Uploaded`, `Processing`, `Ready` or `Failed`. The default sort is `-updated_at`.
For filing, use [teams.moveTemplate](#teams-workspace-identity-and-signer-language).

Document creation and estimate operations for templates appear in the Documents table because that is how the
official documentation categorizes them.

### Users — 4 operations

| Operation | SDK method | Request | Return | Statuses |
|---|---|---|---|---|
| **GET** `/users/self` | `users.getSelf()` | — | `User` | 200, 401, 403, 500 |
| **GET** `/users/self/notification-preferences` | `users.getNotificationPreferences()` | — | `NotificationPreferences` | 200, 401, 403, 500 |
| **PUT** `/users/self/notification-preferences` | `users.updateNotificationPreferences(preferences)` | Partial `NotificationPreferences` | Complete `NotificationPreferences` | 200, 400, 401, 403, 500 |
| **GET** `/users/self/stats` | `users.stats([params])` | Stats query | `List<DocumentStatsRow>` | 200, 400, 401, 403, 500 |

### Webhooks — 14 operations

| Operation | SDK method | Request | Return | Statuses |
|---|---|---|---|---|
| **GET** `/accounts/{accountId}/webhooks/subscriptions` | `webhooks.getSubscription([accountId])` | — | `WebhookSubscription` | 200, 401, 403, 404, 500 |
| **PUT** `/accounts/{accountId}/webhooks/subscriptions` | `webhooks.register(payload[, accountId])` / `update(...)` | Webhook subscription | `WebhookSubscription` | 200, 400, 401, 403, 404, 500 |
| **PUT** `/accounts/{accountId}/webhooks/inactivate` | `webhooks.inactivate([accountId])` | — | `WebhookSubscription` | 200, 401, 403, 404, 500 |
| **GET** `/accounts/{accountId}/webhooks/endpoints` | `webhooks.listEndpoints([accountId])` / `listEndpointsByUrl(url[, accountId])` | Optional exact `url` | `List<WebhookEndpoint>`, oldest first | 200, 401, 403, 404, 500 |
| **POST** `/accounts/{accountId}/webhooks/endpoints` | `webhooks.createEndpoint(payload[, accountId])` | Webhook endpoint | `WebhookEndpoint` | 200, 400, 401, 403, 404, 500 |
| **DELETE** `/accounts/{accountId}/webhooks/endpoints` | `webhooks.deleteEndpointByUrl(url[, accountId])` | Required `url` query | `void` | 200, 400, 401, 403, 404, 500 |
| **GET** `/accounts/{accountId}/webhooks/endpoints/{endpointId}` | `webhooks.getEndpoint(endpointId[, accountId])` | — | `WebhookEndpoint` | 200, 401, 403, 404, 500 |
| **PUT** `/accounts/{accountId}/webhooks/endpoints/{endpointId}` | `webhooks.updateEndpoint(endpointId, payload[, accountId])` | Partial webhook endpoint | `WebhookEndpoint` | 200, 400, 401, 403, 404, 500 |
| **DELETE** `/accounts/{accountId}/webhooks/endpoints/{endpointId}` | `webhooks.deleteEndpoint(endpointId[, accountId])` | — | `void` | 200, 401, 403, 404, 500 |
| **GET** `/accounts/{accountId}/webhooks/endpoints/{endpointId}/secret` | `webhooks.getEndpointSecret(endpointId[, accountId])` | — | `String` secret | 200, 400 (signing disabled), 401, 403, 404, 500 |
| **POST** `/accounts/{accountId}/webhooks/endpoints/{endpointId}/secret/rotate` | `webhooks.rotateEndpointSecret(endpointId[, accountId])` / `(endpointId, keepPrevious[, accountId])` | Optional `{keep_previous: boolean}` | `String` / `WebhookSecretRotation` | 200, 400 (signing disabled), 401, 403, 404, 500 |
| **GET** `/webhooks/event-types` | `webhooks.listEventTypes()` | — | `List<WebhookEventTypeInfo>` | 200, 401, 403, 500 |
| **GET** `/accounts/{accountId}/webhooks` | `webhooks.listDispatches([params][, accountId])` | Webhook-history query | `PaginatedResult<WebhookDispatch>` | 200, 400, 401, 403, 404, 500 |
| **POST** `/accounts/{accountId}/webhooks/{historyId}/retry` | `webhooks.retryDispatch(historyId[, accountId])` | — | `WebhookDispatch` | 200, 400, 401, 403, 404, 500 |

## Teams, workspace identity and signer language

All account paths accept a final `accountId` override. Request objects below are JSON. For team deletion
`team_id` is a query parameter. See the [Java and JSON examples](EXAMPLES.md#teams-and-workspace-identity).

| Operation | SDK method | Request | Return | Statuses |
|---|---|---|---|---|
| **GET** `/accounts/{accountId}/teams` | `teams.list()` | — | `List<Team>` | 200, 401, 403, 404, 500 |
| **POST** `/accounts/{accountId}/teams` | `teams.create(name, visibility[, accountId])` or `create(name, visibility, idempotencyKey, accountId)` | `{name, visibility?}`; optional `Idempotency-Key` header | `Team` | 200, 400, 401, 403, 404, 409, 500 |
| **PUT** `/accounts/{accountId}/teams/{teamId}` | `teams.update(teamId, name, visibility)` | `{name?, visibility?}` | `Team` | 200, 400, 401, 403, 404, 500 |
| **DELETE** `/accounts/{accountId}/teams/{teamId}` | `teams.delete(teamId, destination)` | Optional `team_id` | `boolean` from `{deleted}` | 200, 400, 401, 403, 404, 409, 500 |
| **PUT** `/accounts/{accountId}/teams/{teamId}/move` | `teams.move(teamId, destination)` | `{team_id: string or null}` | `Team.MoveResult` | 200, 400, 401, 403, 404, 500 |
| **POST** `/accounts/{accountId}/teams/{teamId}/members` | `teams.addMembers(teamId, userIds)` | `{user_ids: string[]}` | `Team.Membership` | 200, 400, 401, 403, 404, 500 |
| **DELETE** `/accounts/{accountId}/teams/{teamId}/members/{userId}` | `teams.removeMember(teamId, userId)` | — | `Team` | 200, 401, 403, 404, 500 |
| **GET** `/accounts/{accountId}/members/{userId}/credentials` | `teams.getCredentialReach(userId)` | — | `TeamCredentialReach` | 200, 401, 403, 404, 500 |
| **PUT** `/accounts/{accountId}/members/{userId}/credentials` | `teams.setCredentialReach(userId, apiKey, oauthGrants)` | `{api_key?: boolean, oauth_grants?: map<grantId,boolean>}` | `TeamCredentialReach` | 200, 400, 401, 403, 404, 500 |
| **PUT** `/documents/{documentId}/team` | `teams.moveDocument(documentId, destination)` | `{team_id: string or null}` | `DocumentDetails` | 200, 400, 401, 403, 404, 500 |
| **PUT** `/accounts/{accountId}/envelopes/{envelopeId}/team` | `teams.moveEnvelope(envelopeId, destination)` | `{team_id: string or null}` | `DocumentEnvelope` | 200, 400, 401, 403, 404, 500 |
| **PUT** `/accounts/{accountId}/templates/{templateId}/team` | `teams.moveTemplate(templateId, destination[, accountId])` | `{team_id: string or null}` | `TemplateDetails` | 200, 400, 401, 403, 404, 500 |
| **GET** `/accounts/{accountId}/customer` | `accounts.getIdentity()` | — | `AccountIdentity` | 200, 401, 403, 404, 500 |
| **PUT** `/accounts/{accountId}/customer` | `accounts.updateIdentity(identity)` | Editable `AccountIdentity` fields | `AccountIdentity` | 200, 400, 401, 403, 404, 500 |
| **PUT** `/signers/language` | `signerSelf.setLanguage(code, language)` | `signer-access-code` query and `{language}` | `String` from `{language}` | 200, 400, 401, 410, 500 |

| Model | Complete fields |
|---|---|
| `Team` | `resource?`, `id`, `name` (1–64 characters), `visibility` (`team` by default or `sender`), `member_ids: string[]`, ISO 8601 `created_at` and `updated_at` |
| `Team.MoveResult` | `documents`, `envelopes` and `templates` integer counts |
| `Team.Membership` | `team: Team`, `credentials: TeamCredentialReach[]` (empty for OAuth callers) |
| `TeamCredentialReach` | `user_id?` (on member addition), `api_key: boolean`, `oauth_grants: Grant[]` |
| `TeamCredentialReach.Grant` | `id`, `client?`, `workspace_wide: boolean` |
| `AccountIdentity` | `name`, `taxpayer_id` (CPF or CNPJ), `phone_number`, `email`, `municipal_inscription?`, `state_inscription?`, `company?`, `address: Address`. Only responses include `resource?`, `id` and ISO 8601 `created_at`, `updated_at` |
| `AccountIdentity.Address` | `line1`, `line2?`, `house_number`, `neighborhood`, `city?`, `state?`, `postal_code`. All address values are strings |

Use `teams:read` to list teams and `teams:write` for owner administration. A team shares documents with
members unless visibility is `sender`. Owners see all documents. A document outside a team is visible
to the whole workspace. Hidden items are absent from lists and return 404 on lookup. Creating or changing
teams, adding members, filing into a team and widening access require the Teams feature (`403 PlanRestricted`).

Use null to omit unchanged fields on update. For a **move**, null explicitly removes team restrictions
and requires an owner. A sender may file their own documents into a team they belong to. Move an envelope
as a unit. A non-owner must have sent every document it has held, including removed ones. For **delete**,
null refuses a nonempty team (409), a destination ID moves its contents, and an empty string makes its
contents workspace-visible. Scheduled sends keep their execution time.

Moving a template needs `templates:write` for OAuth. An owner may move any template. Its creator can
file it in a team they belong to. Null or an empty string clears the team for owners. All members can
see their team's templates, including on a `sender` team. New documents inherit the template team and
specifying a different team returns 400. Existing documents stay in place.

Only owners with API key or user-session authentication can read or change credential reach and identity.
A reach flag of `true` grants visibility across teams and `false` restores the member's limits. Omit a
setting to leave it untouched. These operations never issue a key. The first identity save needs all
non-optional editable fields above. Before setup all fields, including those inside `address`, can be null.
Later updates omit nulls and can send only the changed fields.

The signer can choose `pt-BR` or `en` before verification. Regional variants normalize to a supported language.
This preference persists for later requests in that workspace. A closed code can return 410.

## SDK extensions

These public methods compose official operations, provide typed aliases, or expose additional request forms:

| Method | Behavior and result |
|---|---|
| `AssinafyClient.create(...)` | Builds an API-key client; optional configurator can set timeout, retries, or base URL |
| `AssinafyClient.fromConfig(map)` | Accepts snake/camel variants for API key, token, account ID, and base URL; API key wins over token |
| `uploadAndRequestSignatures(options)` | Uploads a supported document, optionally polls until ready, finds or creates signers by email, and creates a virtual assignment with optional `setRequireSignatureImage(true)`; on failure, requests deletion with `unassigned_only=true` while preserving reusable account-scoped signers; returns `UploadAndRequestSignaturesResult` |
| `documents.waitUntilReady(id[, maxWaitMs, pollIntervalMs])` | Polls document details until `metadata_ready`, `pending_signature`, or `certificated`; throws on processing failure or timeout |
| `documents.isFullySigned(id)` | Returns true for `certificated`, a positive completed summary, or a non-empty signer list whose `completed` flags are all true |
| `documents.getSigningProgress(id)` | Derives `signed`, `total`, `pending`, and `percentage` from the assignment summary, falling back to signer `completed` flags |
| `documents.download(id)` | Alias for the `certificated` artifact |
| `assignments.clearExpiration(...)` | Sends the additional `expires_at: null` request form |
| `assignments.signEntries(...)` | Type-safe collect submission using `AssignmentSignEntry`; delegates to `sign(...)` |
| `signers.findByEmail(email[, accountId])` | Searches every reported page (50 candidates per page) and returns an exact case-insensitive email match or null |
| `signers.findOrCreate(payload[, accountId])` | Reuses an exact email match when email is supplied; otherwise creates; re-queries after duplicate-email 400/409 races |
| Field validation overloads with `signerAccessCode` | Send the required `signer-access-code` query parameter, without workspace credentials, on single or multiple validation requests |
| `signerSelf.uploadSignature(...)` with JPEG bytes | Detects JPEG input and sends `image/jpeg`; the official operation documents PNG |
| `signerSelf.downloadDocument(..., signerAccessCode)` | Adds `signer-access-code` to the signer artifact request |
| `WhatsappNotification.buttons[].url` | Additional response field retained by the Java model when present |
| Concise `DocumentStatsRow` accessors | Java-only aliases for canonical notification/verification counters; historical input names deserialize without changing serialized JSON |
| `webhooks.update(...)` | Alias for create-or-replace `register(...)` |
| `new WebhookVerifier(secret).verify(id, timestamp, signature, body)` | Verifies a signed delivery's Standard Webhooks signature and timestamp, then returns the parsed `WebhookEvent`; makes no HTTP request |
| `templates.get(templateId[, accountId])` | Calls `GET /accounts/{accountId}/templates/{templateId}` and returns `TemplateDetails`; this detail route is outside the official operation list |
| `OAuthResource.generateCodeVerifier()` | Returns a fresh 43-character RFC 7636 PKCE verifier from `SecureRandom` |
| `OAuthResource.generateState()` | Returns a fresh opaque `state` value for CSRF protection on the redirect URI |
| `oauth.authorizationUrl(request)` | Builds the authorization-server URL, deriving the `S256` challenge from the verifier so the two can never disagree; makes no HTTP request |

All account-scoped resource methods expose overloads that either accept an explicit account ID or use the
client default. List methods expose no-argument overloads and parameter-map overloads where applicable.

`UploadAndRequestSignaturesOptions` is constructed with either `(File, signers)` or
`(byte[], fileName, signers)`. Optional setters are `waitForReady` (null/true waits), `message`, `expiresAt`,
`copyReceivers`, and `accountId`. Each `UploadAndRequestSignaturesSigner` contains required `name` and `email`
plus optional `whatsappPhoneNumber`. The result exposes `document`, `assignment`, and `signerIds`. This helper
always creates a virtual assignment with the API's default Email verification/notification behavior; use the
individual resource methods for collect or digital-certificate assignments.

## Webhook deliveries

An account registers one webhook endpoint, or up to three on paid plans. Assinafy sends an HTTP `POST` with
`Content-Type: application/json` to every active endpoint subscribed to the event; each endpoint is delivered
to independently and has its own failure count. Any 2xx response is successful. A connection error, timeout,
408, 429, or 5xx response is attempted up to six times, about ten minutes apart; other non-2xx responses are
final. After ten failed deliveries in a row, the endpoint is paused (`is_held`). The API probes it with its
oldest missed event after 3, 15, and 60 minutes, then every 6 hours. A successful probe lifts the pause of an
active endpoint and delivers missed events oldest first. An event still being retried when the pause
began is not sent if it is older than seven days when the pause lifts. Editing the URL, sending `is_active: true`, or a successful manual retry
also lifts it. The history is retained for seven days and stores up to 2,000 bytes of the response body;
`will_retry` says whether another automatic attempt follows.

| Header | Value |
|---|---|
| `webhook-id` | Message ID, identical on every attempt of the same event to the same endpoint. Deduplicate on it |
| `webhook-timestamp` | Unix seconds of the attempt |
| `webhook-signature` | Present only when the endpoint has `signing_enabled`; one or more space-separated `v1,<base64>` entries |

### Verifying signatures

Signatures follow [Standard Webhooks](https://www.standardwebhooks.com): the HMAC-SHA256 of
`{webhook-id}.{webhook-timestamp}.{raw body}`, keyed with the base64-decoded part of the secret after
`whsec_`. `WebhookVerifier` implements it:

```java
WebhookVerifier verifier = new WebhookVerifier(storedEndpointSecret);

WebhookEvent event = verifier.verify(
        request.getHeader("webhook-id"),
        request.getHeader("webhook-timestamp"),
        request.getHeader("webhook-signature"),
        rawBodyBytes);
```

`verify` throws `ValidationException` when a header is missing, the timestamp is more than five minutes
(`WebhookVerifier.TOLERANCE`) from the local clock, no signature entry matches (constant-time check), or
the body is not a webhook event. Pass the body exactly as received; re-serialized JSON does not verify. Rotating
the secret takes effect immediately by default. `rotateEndpointSecret(id, true)` keeps the replaced secret for
24 hours and returns `previousSecretExpiresAt()`; deliveries carry both signatures during the overlap.

### Delivery body

Every body has this shape, parsed as `WebhookEvent`:

```json
{
  "id": 12345,
  "event": "signer_signed_document",
  "message": null,
  "payload": { "signer_full_name": "Example Signer" },
  "origin": {
    "ip": "203.0.113.10",
    "user-agent": "Example Client",
    "location": { "city": "São Paulo", "region_code": "SP", "country": "BR", "timezone": "America/Sao_Paulo" }
  },
  "created_at": 1787241600,
  "subject": { "type": "Signer", "id": "signer-id" },
  "object": { "type": "Document", "id": "document-id" },
  "account_id": "account-id"
}
```

`message` is reserved and currently null; `payload` and `origin` may be null, and a `payload` that records
nothing can arrive as `[]` (the SDK reads it as null). `origin.location` is present when known; the IP address
and location are personal data, so keep them out of logs. `created_at`, and the `*_at`
fields inside `subject` and `object`, are Unix seconds. `subject` and `object` are polymorphic and include
`type` (`User`, `Signer`, `Account`, `Document`, or `Template`) followed by that resource's fields. Document
objects include expanded assignment/pages. Account objects omit integration dispatch history.

The event catalog includes:

| Event | Subject | Object | Event-specific `payload` keys |
|---|---|---|---|
| `document_uploaded` | User | Document | — |
| `document_metadata_ready` | User | Document | — |
| `document_prepared` | User | Document | — |
| `assignment_created` | User | Document | `user_name`, `user_email`, `user_telephone` |
| `document_ready` | Account | Document | — |
| `document_processing_failed` | Account | Document | `error_message` |
| `signature_requested` | User or Document | Document | `signer_full_name`, `signer_email`, `signer_whatsapp_phone_number`, `notification_method` |
| `signature_reminder_sent` | Document | Document | `signer_full_name`, `signer_email`, `signer_whatsapp_phone_number`, `notification_method` (one event per method) |
| `signature_request_delivery_failed` | Signer | Document | `signer_full_name`, `signer_email`, `signer_whatsapp_phone_number`, `notification_method` (`whatsapp` or `email`) |
| `signature_request_delivered` | Signer | Document | `signer_full_name`, `signer_email`, `signer_whatsapp_phone_number`, `notification_method` (`email`) |
| `signature_request_opened` | Signer | Document | `signer_full_name`, `signer_email`, `signer_whatsapp_phone_number`, `notification_method` (`email`) |
| `signer_created` | User | Signer | `signer_full_name` |
| `signer_email_verified` | Signer | Document | `signer_full_name`, `signer_email` |
| `signer_whatsapp_verified` | Signer | Document | `signer_full_name`, `signer_whatsapp_phone_number` |
| `signer_data_confirmed` | Signer | Document | `signer_full_name`, `signer_email`, `signer_whatsapp_phone_number`, `verification_method` |
| `signer_viewed_document` | Signer | Document | `signer_full_name` |
| `signer_identity_verified` | Signer | Document | `signer_full_name`, `evidence` (when available) |
| `signer_identity_verification_failed` | Signer | Document | `signer_full_name`, `reason` |
| `signer_identity_review_required` | Signer | Document | `signer_full_name`, `reason_codes` |
| `signer_identity_review_approved` | Signer | Document | `signer_full_name`, `reviewer_id`, `reviewer_name`, `reason_codes` |
| `signer_identity_review_rejected` | Signer | Document | `signer_full_name`, `reviewer_id`, `reviewer_name`, `note` |
| `signer_signed_document` | Signer | Document | `signer_full_name` |
| `document_approved` | Signer | Document | `signer_full_name` |
| `approval_rejected` | Signer | Document | `signer_full_name`, `reason` |
| `signer_handoff` | Signer | Document | `signer_full_name`, `replacement_name`, `sender_name`, `sign_as`, `reason` |
| `signer_replaced` | User | Document | `signer_full_name`, `replacement_name`, `sender_name`, `sign_as`, `reason` |
| `signer_rejected_document` | Signer | Document | `signer_full_name` |
| `user_rejected_document` | User | Document | `user_name` |
| `document_expiring` | Document | Document | — |
| `document_expired` | Document | Document | — |
| `template_created` | User | Template | — |
| `template_processed` | User | Template | — |
| `template_processing_failed` | Account | Template | `error_message` |
| `document_contract_updated` | User or Account | Document | `user_name?`, `end_date`, `changed[]`, `changes?` |
| `document_contract_renewal_notice` | Account | Document | `end_date` |
| `document_contract_expiring` | Account | Document | `days_before`, `end_date` |
| `document_contract_expired` | Account | Document | `end_date`, `changed[]`, `changes?` |
| `document_contract_renewed` | Account or User | Document | `end_date`, `changed[]`, `changes?`, `user_name?` |
| `document_contract_terminated` | User | Document | `user_name`, `reason?`, `end_date`, `changed[]`, `changes?` |
| `document_contract_amended` | Account or User | Parent Document | `document_id`, `relation_type`, `number`, `changes?`, `end_date`, `changed[]` |
| `document_contract_amendment_updated` | User | Instrument Document | `user_name`, `parent_document_id?`, `relation_type?`, `terms?`, `changed[]` |

Email delivery and opening events occur once per message on the inviting document, including for envelopes.
They are absent from document and envelope activities. Scanners can trigger an open. A later spam report
can produce a failure after delivery. Read the reason from notification history. A provider refusing a
send immediately appears only in that history.

For `signer_signed_document`, certificate signatures also include `verification_method` (`DigitalCertificate`),
`certificate_holder`, `certificate_type`, `cpf`, `cnpj`, `serial_number`, `issuer` and `signed_at` (Unix seconds).
Identity verification evidence can include `document_type`, `document_name`, `cpf_match`, `name_similarity`,
checks with `name`, `result` and `score`, and `evidence_sha256`. It excludes images. Keep personal data private.
Failure reasons include `provider_declined`, `identity_binding_failed`, `workflow_capability_mismatch`
and `reviewer_rejected`.

On contract edits, `changes` maps changed lifecycle fields to `{from, to}` for status, start and end dates,
term, automatic renewal, renewal length and notice days. Creation omits previous values. Expiration and
termination report status changes. Renewal reports changes to end date, term and status when applicable.

`assignment_created` and `document_metadata_ready` have no guaranteed order. Consumers should deduplicate on
the `webhook-id` header, which also tells deliveries of the same event to different endpoints apart, tolerate
retries, and ignore unknown fields and future event values.

## Envelopes, embedded signing, and delivery controls

`client.envelopes` requires the workspace's Envelopes feature. Each envelope contains 1–20 documents and
1–20 distinct signers. Documents must be `metadata_ready` and unassigned, and every listed signer must be on
at least one document. Envelopes have no signing steps. A digital-certificate signer uses virtual documents
and signs alone on each. Each document keeps its own certificate, status, expiration and copy receivers.

Creation charges one document allowance for the envelope, each signer's notification and biometric check
once, and each certificate signature on each document. Estimate the creation body first. A successful create
means the envelope exists; inspect notification history for delivery failures. `max_total_credits` is a
non-negative `BigDecimal` ceiling; a higher price fails with `409 CreditCeilingExceeded` without creating or
charging anything. The same field is available on assignments and template creation.

Each document lists distinct signer IDs from the envelope. A `collect` document requires field placements in
`entries`. Use `setAllowHandoff(true)` to enable a [one-time handoff](#approvals-handoffs-and-replacements)
for eligible signers. Envelopes do not accept approvers.

Envelope creation accepts a workspace-scoped `Idempotency-Key`. Template document creation accepts a
**template-scoped** key through `CreateDocumentFromTemplateOptions.setIdempotencyKey`. Keys do not expire.
Reusing a key returns the original result regardless of the new body. An in-progress request returns
`409 IdempotencyKeyInUse`. The SDK still sends each mutation once; recovery is an explicit caller decision.

### Operation matrix

Every path below uses the shared transport. Account-scoped methods support a final `accountId` override;
otherwise they use the configured workspace. Null list responses become empty lists.

| HTTP operation | Java method | Request | Returned data | Statuses |
|---|---|---|---|---|
| **GET** `/accounts/{accountId}/envelopes` | `envelopes.list([params[, accountId]])` | `search`, `status=open\|closed`, `page`, `per-page` | `PaginatedResult<DocumentEnvelope>` | 200, 400, 401, 403, 404, 500 |
| **POST** `/accounts/{accountId}/envelopes` | `envelopes.create(payload[, idempotencyKey[, accountId]])` | `CreateEnvelopePayload`; optional `Idempotency-Key` header | `DocumentEnvelope` | 200, 400, 401, 403, 404, 409, 429, 500, 503 |
| **POST** `/accounts/{accountId}/envelopes/estimate-cost` | `envelopes.estimateCost(payload[, accountId])` | Creation payload; ceiling ignored | `CostEstimate` | 200, 400, 401, 403, 404, 500 |
| **GET** `/accounts/{accountId}/envelopes/{envelopeId}` | `envelopes.get(id[, accountId])` | — | `DocumentEnvelope` | 200, 401, 403, 404, 500 |
| **PATCH** `/accounts/{accountId}/envelopes/{envelopeId}` | `envelopes.update(id, payload[, accountId])` | `UpdateEnvelopePayload` | `DocumentEnvelope` | 200, 400, 401, 403, 404, 500 |
| **DELETE** `/accounts/{accountId}/envelopes/{envelopeId}` | `envelopes.delete(id[, accountId])` | All documents must be closed | void; documents remain | 200, 401, 403, 404, 409, 500 |
| **GET** `/accounts/{accountId}/envelopes/{envelopeId}/activities` | `envelopes.activities(id, params[, accountId])` | `sort=id\|-id\|event\|-event`, `page`, `per-page` | `PaginatedResult<DocumentActivity>` with document ID/name | 200, 401, 403, 404, 500 |
| **GET** `/accounts/{accountId}/envelopes/{envelopeId}/download/{artifactName}` | `envelopes.download(id, artifact[, accountId])` | `original`, `certificated`, `certificate-page`, `pades`, `bundle` | ZIP `byte[]` | 200, 401, 403, 404, 500 |
| **PUT** `/accounts/{accountId}/envelopes/{envelopeId}/cancel` | `envelopes.cancel(id[, accountId])` | — | `List<EnvelopeCancellation>` | 200, 401, 403, 404, 500 |
| **PUT** `/accounts/{accountId}/envelopes/{envelopeId}/signers/{signerId}/resend` | `envelopes.resend(id, signerId[, accountId])` | — | `EnvelopeResend` | 200, 400, 401, 403, 404, 409, 429, 500, 503 |
| **POST** `/accounts/{accountId}/envelopes/{envelopeId}/documents` | `envelopes.addDocument(id, payload[, accountId])` | `EnvelopeDocumentPayload` | `DocumentEnvelope` | 200, 400, 401, 403, 404, 409, 429, 500, 503 |
| **DELETE** `/accounts/{accountId}/envelopes/{envelopeId}/documents/{documentId}` | `envelopes.removeDocument(id, documentId[, accountId])` | — | `DocumentEnvelope`; removed document is cancelled | 200, 401, 403, 404, 409, 500 |
| **GET** `/accounts/{accountId}/embed-origins` | `embed.listOrigins([accountId])` | — | `List<EmbedOrigin>` | 200, 401, 403, 404, 500 |
| **POST** `/accounts/{accountId}/embed-origins` | `embed.addOrigin(origin[, accountId])` | `{origin: string}` | `EmbedOrigin` | 200, 400, 401, 403, 404, 500 |
| **PUT** `/accounts/{accountId}/embed-origins/{originId}` | `embed.updateOrigin(id, origin[, accountId])` | `{origin: string}` | `EmbedOrigin` | 200, 400, 401, 403, 404, 500 |
| **DELETE** `/accounts/{accountId}/embed-origins/{originId}` | `embed.deleteOrigin(id[, accountId])` | — | void | 200, 401, 403, 404, 500 |
| **POST** `/documents/{documentId}/assignments/{assignmentId}/signers/{signerId}/embed-sessions` | `embed.createSession(documentId, assignmentId, signerId)` | — | `EmbedSession` | 200, 400, 401, 403, 404, 409, 429, 500 |
| **POST** `/embed/sessions/{token}/exchange` | `embed.exchange(token, parentOrigin)` | Optional `{parent_origin: string}` | `EmbedSessionExchange`; hosted embed page only | 200, 400, 409, 410, 500 |
| **GET** `/accounts/{accountId}/usage` | `accounts.usage([accountId])` | — | `AccountUsage` | 200, 401, 403, 404, 500 |
| **GET** `/accounts/{accountId}/notification-policy` | `accounts.getNotificationPolicy([accountId])` | — | `NotificationPolicy` | 200, 401, 403, 404, 500 |
| **PUT** `/accounts/{accountId}/notification-policy` | `accounts.updateNotificationPolicy(policy[, accountId])` | Non-empty partial `NotificationPolicy` | Complete `NotificationPolicy` | 200, 400, 401, 403, 404, 500 |
| **GET** `/users/self/push-preferences` | `users.getPushPreferences()` | — | `PushPreferences` | 200, 401, 403, 500 |
| **PUT** `/users/self/push-preferences` | `users.updatePushPreferences(preferences)` | Non-empty partial `PushPreferences` | Complete `PushPreferences` | 200, 400, 401, 403, 500 |
| **GET** `/sign/theme` | `signerSelf.getTheme(code)` | `signer-access-code` | `AccountTheme` | 200, 400, 401, 500 |
| **GET** `/sign/logo` | `signerSelf.downloadLogo(code)` | `signer-access-code` | Image `byte[]` | 200, 400, 401, 404, 500 |
| **POST** `/sign/certified-copy` | `signerSelf.requestCertifiedCopy(code[, documentId])` | `signer-access-code`; optional `{document_id: string}` | `CertifiedCopy` | 200, 400, 401, 404, 409, 410, 429, 500 |
| **GET** `/signers/downloads/{token}` | `signerSelf.downloadCertifiedCopy(token, false)` | Token in path | Certified PDF `byte[]` | 200, 302, 404, 410, 500 |
| **GET** `/signers/downloads/{token}/pades` | `signerSelf.downloadCertifiedCopy(token, true)` | Token in path | Qualified PDF `byte[]` | 200, 302, 404, 410, 500 |
| **POST** `/signers/downloads/{token}/resend` | `signerSelf.resendCertifiedCopy(token)` | — | `CertifiedCopy` | 200, 404, 409, 410, 429, 500 |
| **POST** `/accounts/{accountId}/webhooks/endpoints/{endpointId}/test` | `webhooks.testEndpoint(id[, accountId])` | — | `WebhookDispatch` | 200, 401, 403, 404, 429, 500 |

Common errors remain `ApiException`: `400` invalid fields, `401` absent credentials, `403` plan/role/scope
restriction, `404` missing resource, `409` incompatible state or credit ceiling, and `429` rate limiting.
Envelope deletion fails with `EnvelopeOpen` while documents remain open. Downloads return 404 when no document
has the requested artifact. Adding documents and resending can notify signers and spend credits; updates to
name/message/order send no notifications. Cancellation skips documents already closed or entering certification.

### Complete request and response fields

`?` means optional or nullable. Payload beans expose fluent setters; response records expose camelCase
component accessors. `UpdateEnvelopePayload` includes only called setters and preserves an explicit null
message. For ordinary nullable payload fields, null means omitted.

| Model | Complete wire fields |
|---|---|
| `CreateEnvelopePayload` | `name: string` (1–255, no `<`), `message?: string`, `max_total_credits?: number`, `allow_handoff?: boolean`, `require_signature_image?: boolean`, `hide_signers?: boolean`, `hide_signer_count?: boolean`, `reminder?: daily\|weekly`, `signers: SignerRef[]` (1–20, distinct, no `step`), `documents: EnvelopeDocumentPayload[]` (1–20) |
| `EnvelopeDocumentPayload` | `id: string`, `method?: virtual\|collect`, `entries?: CollectAssignmentEntry[]` (required for collect), `signer_ids: string[]` (non-empty, distinct), `expires_at?: string` (ISO 8601 or Unix seconds as text), `copy_receiver_ids?: string[]`, `max_total_credits?: number` (add-document only) |
| `UpdateEnvelopePayload` | `name?: string`, `message?: string\|null`, `document_ids?: string[]` (every current document exactly once) |
| `DocumentEnvelope` | `resource?: string`, `team_id?: string`, `id: string`, `name: string`, `message?: string`, `documents: EnvelopeDocument[]`, `counts: map<string,integer>\|null`, `signing_urls: SigningUrl[]`, `created_at: ISO8601` |
| `EnvelopeDocument` | `id: string`, `position: integer` (from 1), `name: string`, `status: string`, `artifacts: map<string,string>`, `signers: EnvelopeSigner[]` |
| `EnvelopeSigner` | `id: string`, `full_name: string`, `email: string\|null`, `whatsapp_phone_number: string\|null`, `completed: boolean`, `signed_at: ISO8601\|null` |
| `EnvelopeCancellation` | `id: string`, `status: string`, `cancelled: boolean` |
| `EnvelopeResend` | `is_sent: boolean`, `envelope_id: string`, `signer_id: string` |
| `EmbedOrigin` | `id: string`, `origin: string`, `created_at: ISO8601`. The wire adds a `resource` discriminator on create and update, which the record omits |
| `EmbedSession` | `url: string` (single-use bearer URL), `expires_at: ISO8601` |
| `EmbedSessionExchange` | `signer_access_code: string`, `signer_id: string`, `document_id: string`, `verification_method: string`, `embed_origins: string[]` |
| `AccountUsage` | `type: plan\|custom_contract`, `features: AccountUsage.Feature[]` (`id`, `code`, `name`), `plan: string\|null`, `documents_renewal_date: date\|null`, `balances: {documents: Balance, credits: Balance}` |
| `Balance` | `balance: number\|null` (null for unlimited), `limit: number\|null`, `spent: number`; Java uses `BigDecimal` |
| `NotificationPolicy` | `editable: boolean` (response only, never serialized), `owners_receive_all: boolean`, `events: map<string,boolean>` |
| `PushPreferences` | Boolean `SignerViewed`, `SignerSigned`, `DocumentCompleted`, `SignerDeclined`, `DocumentAboutToExpire`, `DocumentExpired`, `SignerIdentityReviewRequired`, `SignerWhatsappFailed` |
| `CertifiedCopy` | `available: boolean`, `notification_method: Email\|Whatsapp\|null`, `resends_left: integer\|null`, `sent_to?: string` (masked contact after delivery) |
| `WebhookSecretRotation` | `secret: string`, `previous_secret_expires_at: ISO8601\|null` |

`SignerRef` and `TemplateSigner` also accept `embedded?: boolean`. `SigningUrl` returns `embedded?: boolean`
and a null URL for embedded signers. Assignment and template creation accept `max_total_credits` and
`require_signature_image`. The [assignment key](#assignment-create-and-estimate) is scoped to one document.

`WorkspaceAccount.signing_features`, requested with `accounts.get(Map.of("expand", "signing_features"), accountId)`,
contains boolean `DigitalCertificate`, `VerificationIdDocumentFaceMatchBasic`, `WhatsappNotification`,
`VerificationBypass`, `Teams`, and `Embed`. Features do not guarantee sufficient credits or eligibility at send time.
`documents.details(id, params)` supports `expand=envelope_id,envelope`. The expanded envelope is its ID/name;
other `DocumentEnvelope` components are null. `contracts.related(id, params, accountId)` supports `expand=document`.
`documents.thumbnail(id, artifact)` and `downloadPage(id, pageId, artifact)` render the signed document with
`certificated` for workspace callers. Signer codes can only read original renders. `detailsAsSigner`
returns only the signer's own assignment items and omits `signers`, `signing_urls`, `copy_receivers` and
`summary`. The signer list and compact search honor the current signing step and envelope. Use
`sort=name` or `sort=updated_at` with an optional `-` prefix for descending order. Multiple statuses
match any listed status. Workspace tag filters require every listed tag. See [signer documents](EXAMPLES.md#signer-documents).

### Embedded signing

Register at most ten exact origins (`https://host[:port]`, without credentials, query, fragment, wildcard or
path other than `/`). HTTP is allowed only for `localhost` and `127.0.0.1`. The API normalizes hostname case,
default ports and trailing slash. Origin management and session minting require an API key or user session and the Embed feature;
session minting also requires an owner or organizer. Third-party OAuth cannot perform either operation. Embedded verification supports Email or Whatsapp.

Create the assignment/template/envelope signer with `embedded=true`, then mint a session each time the signer
opens the page. Load its URL in an iframe on a registered origin within five minutes. Do not log the URL,
store it in browser storage or exchange its token in your integration; the hosted page exchanges it once.
Even a refused exchange spends the token. An invalid/expired token returns `410 embed_session_invalid`;
session creation may return `409 already_signed`, `document_not_ready`, `document_unavailable` or
`embed_origins_missing`, and allows at most 30 sessions per hour for each signer of an assignment. Token requests never carry
workspace credentials, including across redirects. Embedded signers still need the configured identity check.

### Signer access and certified copies

On `signerSelf.listDocuments`, `DocumentDetails.getReadable()` reports whether the current code meets
each document's pre-reading checks. A false value means the signer needs the document's own link. A
certificate signer must confirm data and terms. A biometric signer may read while in review or approved.
True does not guarantee that the signing step has started or the document remains open. The flag is
absent for workspace credentials.

Before reading `/sign` or signing, confirm signer data and terms with
`confirmSignerData(..., new ConfirmSignerDataPayload().setHasAcceptedTerms(true))`. The current confirmation
fields are `email`, `whatsapp_phone_number`, and `has_accepted_terms`. Successful confirmation and OTP
verification return `data: []`, represented by Java null; legacy object responses remain readable.
Five wrong OTP attempts within fifteen minutes cause 429, even for a correct code until the window ends.

`getSign(code, terms, "envelope", documentId)` selects another document belonging to the same signer's envelope.
`getCurrentDocument(signerId, code, "envelope")` exposes the envelope summary. Thirty minutes after all of the
signer's documents close, or after workspace deletion, signer access closes: most signer endpoints return 410.
`getSign` still returns ID/name/status, limited `current_signer`, `is_signer_access_closed`, and `certified_copy`.

Certified-copy requests use the contact recorded during signing, never a later changed signer record.
Email permits one resend per two minutes and ten per day; WhatsApp permits one per signature request.
Completion download links last seven days; resent links last thirty minutes. Expired/unknown links redirect
to an HTML page, which binary helpers reject with `ApiException`. Public legacy artifact URLs are kept as
methods for compatibility but no longer provide certified PDFs. A signer access code downloads only `original`;
use the delivered token for a certified/PAdES copy. Copy-receiver download tokens cannot request a resend.

### Notification policies and webhook tests

Usage, personal email/push preferences, workspace notification policies, watchers, embed origins and embed-session creation are
unavailable to third-party OAuth applications regardless of scopes. Only workspace owners update the policy.
The policy's event map contains the 14 document and contract email keys plus `SignerViewed`, `SignerSigned`
and `SignerIdentityReviewRequired`. False suppresses an event on all channels for the workspace, except
identity-review email, which is always sent. `owners_receive_all` enables owners' push alerts for members'
documents; personal preferences still apply. Unknown event keys, null/non-boolean values and empty updates
are rejected without changes. Push preferences are separate from email preferences and default to true.

`webhooks.testEndpoint` sends a `webhook_test` immediately, even to an inactive or paused endpoint. It neither
lifts a pause nor counts toward one. It returns a `WebhookDispatch` with `kind=manual`, `duration_ms`, and the
attempt outcome; the endpoint has ten seconds to answer. Tests are limited to ten per user per ten minutes.
The event has null `payload`/`origin`, names the endpoint in `subject`/`object`, carries no secret, and cannot be
subscribed to. OAuth requires `webhooks:write`. Secret rotation with `keep_previous=true` returns the new
secret and a 24-hour previous-secret expiration. Store the new secret immediately; rotation is never retried.

## Scheduled sends, watchers and delivery history

Account-scoped overloads accept an optional account ID and otherwise use the configured workspace.

| Operation | SDK method | Request | Return | Statuses |
|---|---|---|---|---|
| **POST** `/documents/{documentId}/scheduled-sends` | `assignments.schedule(documentId, payload, sendAt)` | Assignment create with explicit `signers` plus `send_at` | `ScheduledSend` | 200, 400, 401, 403, 404, 500 |
| **POST** `/accounts/{accountId}/scheduled-sends` | `envelopes.schedule(payload, sendAt[, accountId])` | Envelope create plus `send_at`; no idempotency key | `ScheduledSend` | 200, 400, 401, 403, 404, 500 |
| **GET** `/accounts/{accountId}/scheduled-sends` | `scheduledSends.list([params][, accountId])` | Optional `document_id`, `page`, `per-page` | `PaginatedResult<ScheduledSend>` | 200, 400, 401, 403, 404, 500 |
| **PUT** `/accounts/{accountId}/scheduled-sends/{scheduledSendId}/cancel` | `scheduledSends.cancel(id[, accountId])` | Empty body | `ScheduledSend` | 200, 401, 403, 404, 409, 500 |
| **PUT** `/accounts/{accountId}/scheduled-sends/{scheduledSendId}/send` | `scheduledSends.sendNow(id[, accountId])` | Empty body; a refusal leaves the job pending | `ScheduledSend` | 200, 400, 401, 403, 404, 409, 429, 500, 503 |
| **GET** `/documents/{documentId}/signer-capacities` | `assignments.signerCapacities(documentId)` | — | `List<SignerCapacity>` | 200, 401, 403, 404, 500 |
| **GET** `/documents/{documentId}/watchers` | `documents.listWatchers(documentId)` | — | `List<Signer>` | 200, 401, 403, 404, 500 |
| **PUT** `/documents/{documentId}/watchers` | `documents.setWatchers(documentId, ids)` | `{ "watcher_ids": ["contact-id"] }`; empty list clears | `List<Signer>` | 200, 400, 401, 403, 404, 500 |
| **GET** `/documents/{documentId}/notification-history` | `documents.notificationHistory(documentId)` | — | `List<SignerNotificationHistory>` | 200, 401, 403, 404, 500 |
| **POST** `/accounts/{accountId}/envelopes/{envelopeId}/signers/{signerId}/estimate-resend-cost` | `envelopes.estimateResendCost(envelopeId, signerId[, accountId])` | Empty body | `ResendCostEstimate` | 200, 401, 403, 404, 500 |

### Scheduling

`sendAt` is an ISO 8601 string with timezone and whole seconds, for example `2027-01-01T12:00:00Z`.
Use `OffsetDateTime.now(ZoneOffset.UTC).withNano(0).plusDays(1).toString()` for a date relative to now.
The API also accepts Unix seconds as text. Send time must be between one hour and ninety days in the future;
a supplied assignment or envelope-document expiration must be at least two hours after it.
New schedules require an active paid plan or contract (403 `PlanRestricted` otherwise). Existing jobs
remain available after a plan change. Scheduling uses the full create payload, including credit ceilings.
It checks request shape, workspace contacts and features now, but sends nothing and charges nothing.
The document remains unchanged and may still be sent directly; that makes its queued send fail later.
Only one pending/processing scheduled send may include a given document.

The server checks due jobs every five minutes and revalidates the original member's permissions, contacts,
features, balance and credit ceiling when sending. Automatic failure stores `failure_reason` and emails the
scheduling member, or active owners if that member left. No other member impersonates the departed sender.
`sendNow` executes immediately; a refusal leaves the send pending, without a failure email. While a Free-plan
workspace's daily signer email limit holds a pending send back, `next_attempt_at` says when it is retried. Only pending jobs
can be cancelled or sent; other states return 409. Scheduling has no idempotency-key support and the SDK
never retries these mutations. List returns all statuses, newest first, with header pagination (20 per page
by default). Request `documents:write` to schedule, cancel or send now. Request both `documents:read` and
`documents:write` for `scheduledSends.list`, which also exposes failure reasons.

Complete unwrapped `ScheduledSend` response:

```json
{
  "resource": "scheduled_send",
  "id": "scheduled-id",
  "type": "assignment",
  "document_ids": ["document-id"],
  "status": "pending",
  "send_at": "2027-01-01T12:00:00Z",
  "next_attempt_at": null,
  "assignment_id": null,
  "envelope_id": null,
  "failure_reason": null,
  "created_at": "2026-12-31T12:00:00Z",
  "processed_at": null
}
```

`type` is `assignment` or `envelope`; `status` is `pending`, `processing`, `sent`, `cancelled` or `failed`.
A successful send fills `assignment_id` or `envelope_id`; processing time and failure reason are nullable.
The same model is returned by scheduling, cancellation, immediate send and each list item.

### Signing capacity and watchers

`SignerRef.setSignAs(value)` sets the certificate label for assignments and envelopes, including estimates.
`TemplateSigner.setSignAs(value)` sets it per role. Copy receivers ignore it. An envelope applies the
capacity to every document that signer signs, including later additions.
Omitted/null means `Sign`; it does not alter verification or signing permissions. Accepted labels are
`Sign`, `Approve`, `Acknowledge`, `Party`, `Witness`, `Intervening`, `Receipt`, `IssuerEndorserGuarantor`,
`IssuerEndorserGuarantorSurety`, `Surety`, `PartySurety`, `JointDebtor`, `PartyJointDebtor`, `ContractingParty`,
`ContractedParty`, `Landlord`, `Tenant`, `Buyer`, `Seller`, `AttorneyInFact`, `LegalRepresentative`, `Employer`,
and `Employee`.

For an assignment, list the same exact contact ID twice only for two distinct, explicit capacities.
Use identical verification, notification, step and embedding settings. The contact signs once, receives
one invitation and is billed once. For collect, supply a matching fourth argument to every
`CollectFieldPlacement` for that contact, with at least
one field per capacity. The three-argument constructor omits `sign_as`. The assignment lists that
signer once, while the certificate and capacity lookup have one row per capacity.

`signerCapacities` returns `[ { "signer_id": "signer-id", "sign_as": "Witness" } ]` in assignment signer order,
or an empty list before sending. It requires `documents:read` for OAuth.

Watchers are up to ten workspace contacts with email addresses. Both watcher routes require an API key or
user session, not third-party OAuth. Setting replaces the entire list; an empty list clears it. Changes are
allowed before sending and until the document ends. Returned contacts use the complete `Signer` schema above,
in supplied order, omitting deleted contacts. Watchers receive one queued email on decline, expiry or completion,
containing the document/sender names and declining signer when relevant, without any document link or file.
Workspace notification preferences do not suppress watcher email. A signer also listed as a watcher receives both.

### Delivery history and envelope reminders

`notificationHistory` requires `documents:read` for OAuth, preserves assignment signer order, and returns an
empty list before sending. Its complete unwrapped response is:

```json
[
  {
    "signer_id": "signer-id",
    "notification_history": [
      {
        "event": "signature_request",
        "status": "opened",
        "error_code": null,
        "error_message": null,
        "sent_at": "2027-01-01T12:00:00Z",
        "failed_at": null,
        "delivered_at": "2027-01-01T12:00:05Z",
        "opened_at": "2027-01-01T12:05:00Z"
      }
    ]
  }
]
```

`SignerNotificationHistory` contains `signerId()` and `notificationHistory()`; each entry is an
`AssignmentSignerNotification`. Status is `sent`, `delivered`, `opened` or `failed`. Delivery/open times are
nullable; email tracks first delivery/open/click and WhatsApp uses its last delivery/read report.
An open timestamp is a hint, not proof of human reading: scanners can open messages and privacy settings can
hide opens. Envelope reminder estimates return the complete `ResendCostEstimate` payload catalog above.
They send and charge nothing, price one message per channel for the whole envelope, and do not promise that
an immediate resend will be accepted. Closed envelopes return 409 on resend; completed signers and frequency
limits can return 400.
