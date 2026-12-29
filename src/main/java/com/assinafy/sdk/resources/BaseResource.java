package com.assinafy.sdk.resources;

import com.assinafy.sdk.exceptions.ApiException;
import com.assinafy.sdk.exceptions.NetworkException;
import com.assinafy.sdk.exceptions.ValidationException;
import com.assinafy.sdk.models.CreateSignerPayload;
import com.assinafy.sdk.models.PaginatedResult;
import com.assinafy.sdk.models.PaginationMeta;
import com.assinafy.sdk.models.Patterns;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JavaType;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import okhttp3.HttpUrl;
import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;
import okio.BufferedSink;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Shared HTTP transport, JSON-envelope parsing, validation, and pagination support for endpoint resources. */
public abstract class BaseResource {

    private static final Pattern PATH_SEGMENT = Pattern.compile("[A-Za-z0-9._~-]+");
    private static final Pattern CHALLENGE_PARAMETER = Pattern.compile("([A-Za-z_]+)=\"([^\"]*)\"");
    private static final String[] ERROR_MESSAGE_KEYS = {"message", "error_description", "error"};
    private static final int MAX_DECLINE_REASON_LENGTH = 2000;

    /** JSON request-body media type used by resource methods. */
    protected static final MediaType JSON = MediaType.get("application/json; charset=utf-8");

    /**
     * Query-parameter name carrying a signer's short-lived access code on signer-facing endpoints. The client
     * sends no workspace credentials on a request that carries it.
     */
    public static final String SIGNER_ACCESS_CODE = "signer-access-code";

    /** Shared HTTP client configured by {@link com.assinafy.sdk.AssinafyClient}. */
    protected final OkHttpClient httpClient;
    private final OkHttpClient mutationClient;

    /** Normalized API base URL without a trailing slash. */
    protected final String baseUrl;
    private final String defaultAccountId;

    /** Shared, thread-safe JSON mapper configured to tolerate unknown response properties. */
    protected static final ObjectMapper MAPPER = createObjectMapper();

    private static ObjectMapper createObjectMapper() {
        ObjectMapper mapper = new ObjectMapper();
        mapper.configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false);
        // The API serializes an empty object as [] in places (an empty payload, metadata or counts map).
        mapper.configure(DeserializationFeature.ACCEPT_EMPTY_ARRAY_AS_NULL_OBJECT, true);
        return mapper;
    }

    /**
     * Creates transport support for one endpoint resource.
     *
     * @param httpClient required shared HTTP client
     * @param baseUrl required HTTPS API base URL, or a loopback HTTP URL for local tests
     * @param defaultAccountId default account identifier, or {@code null}
     * @throws ValidationException when the client or base URL is invalid
     */
    protected BaseResource(OkHttpClient httpClient, String baseUrl, String defaultAccountId) {
        if (httpClient == null) {
            throw new ValidationException("HTTP client is required");
        }
        this.httpClient = httpClient;
        this.mutationClient = httpClient.newBuilder()
                .retryOnConnectionFailure(false).followRedirects(false).build();
        this.baseUrl = normalizeBaseUrl(baseUrl);
        this.defaultAccountId = defaultAccountId;
    }

    /**
     * Validates an API base URL and returns it without a trailing slash. HTTPS is required except for a
     * loopback host, which keeps local tests able to use a plain-HTTP mock server. Credentials, a query, and a
     * fragment are rejected because they would leak into, or be silently dropped from, every request URL.
     *
     * <p>This is the single definition used both by {@link com.assinafy.sdk.AssinafyClient} and by every
     * resource, so the client and its resources can never disagree about what a valid base URL is.</p>
     *
     * @param baseUrl candidate API base URL
     * @return the normalized URL, with any trailing slash removed
     * @throws ValidationException when the URL is blank, unparseable, non-HTTPS, or carries extra URL parts
     */
    public static String normalizeBaseUrl(String baseUrl) {
        if (baseUrl == null || baseUrl.isBlank()) {
            throw new ValidationException("Base URL is required");
        }
        HttpUrl parsed;
        try {
            parsed = HttpUrl.get(baseUrl);
        } catch (IllegalArgumentException e) {
            throw new ValidationException("Base URL must be a valid HTTP or HTTPS URL", e);
        }
        if (!parsed.username().isEmpty() || !parsed.password().isEmpty()
                || parsed.query() != null || parsed.fragment() != null) {
            throw new ValidationException("Base URL must not contain user information, a query, or a fragment");
        }
        String host = parsed.host();
        boolean loopback = "localhost".equalsIgnoreCase(host) || "::1".equals(host) || "127.0.0.1".equals(host);
        if (!"https".equals(parsed.scheme()) && !loopback) {
            throw new ValidationException("Base URL must use HTTPS except for loopback HTTP in local tests");
        }
        String normalized = parsed.toString();
        return normalized.endsWith("/")
                ? normalized.substring(0, normalized.length() - 1)
                : normalized;
    }

    /**
     * Resolves and validates an explicit account identifier or the configured default.
     *
     * @param explicit explicit account identifier, or {@code null} for the default
     * @return validated account identifier
     * @throws ValidationException when neither a valid explicit nor default identifier is available
     */
    protected String accountId(String explicit) {
        String id = explicit != null ? explicit : defaultAccountId;
        if (id == null || id.isBlank()) {
            throw new ValidationException(
                    "Account ID is required. Provide it as a parameter or set a default in the client.");
        }
        return requireId(id, "Account ID");
    }

    /**
     * Builds the {@code /accounts/{accountId}} path prefix for an explicit account or the configured default.
     *
     * @param explicit explicit account identifier, or {@code null} for the default
     * @return validated account path prefix
     * @throws ValidationException when neither a valid explicit nor default identifier is available
     */
    protected String accountPath(String explicit) {
        return "/accounts/" + accountId(explicit);
    }

    /**
     * Builds the {@code /documents/{documentId}/assignments/{assignmentId}} path.
     *
     * @param documentId required document identifier
     * @param assignmentId required assignment identifier
     * @return validated assignment path
     * @throws ValidationException when an identifier is blank or not URL-safe
     */
    protected String assignmentPath(String documentId, String assignmentId) {
        return "/documents/" + requireId(documentId, "Document ID")
                + "/assignments/" + requireId(assignmentId, "Assignment ID");
    }

    /**
     * Builds the {@code /documents/{documentId}/assignments/{assignmentId}/signers/{signerId}} path.
     *
     * @param documentId required document identifier
     * @param assignmentId required assignment identifier
     * @param signerId required signer identifier
     * @return validated assignment-signer path
     * @throws ValidationException when an identifier is blank or not URL-safe
     */
    protected String signerPath(String documentId, String assignmentId, String signerId) {
        return assignmentPath(documentId, assignmentId) + "/signers/" + requireId(signerId, "Signer ID");
    }

    /**
     * Validates a value before inserting it into a URL path segment.
     *
     * @param value identifier to validate
     * @param name human-readable field name used in validation messages
     * @return the validated identifier
     * @throws ValidationException when the value is blank or not URL-unreserved
     */
    protected String requireId(String value, String name) {
        if (value == null || value.isBlank()) {
            throw new ValidationException(name + " is required");
        }
        if (".".equals(value) || "..".equals(value) || !PATH_SEGMENT.matcher(value).matches()) {
            throw new ValidationException(name + " must be a URL-safe path segment");
        }
        return value;
    }

    /**
     * Validates an email address used at an API request boundary.
     *
     * @param value email address to validate
     * @param name human-readable field name used in validation messages
     * @return the validated email address
     * @throws ValidationException when the value is not a basic email address
     */
    protected String requireEmail(String value, String name) {
        if (value == null || !Patterns.EMAIL.matcher(value).matches()) {
            throw new ValidationException(name + " must be a valid email address");
        }
        return value;
    }

    /**
     * Validates that a required value is present.
     *
     * @param value value to validate
     * @param name human-readable field name used in validation messages
     * @throws ValidationException when the value is absent or blank
     */
    protected static void requireValue(String value, String name) {
        if (value == null || value.isBlank()) {
            throw new ValidationException(name + " is required");
        }
    }

    void requireDocumentIds(List<String> documentIds) {
        if (documentIds == null || documentIds.isEmpty()) {
            throw new ValidationException("At least one document ID is required");
        }
        for (String documentId : documentIds) {
            requireId(documentId, "Document ID");
        }
    }

    Map<String, Object> transferBody(List<String> documentIds, String reason) {
        requireDocumentIds(documentIds);
        requireValue(reason, "Transfer reason");
        if (reason.codePointCount(0, reason.length()) > 255) {
            throw new ValidationException("Transfer reason must be at most 255 characters");
        }
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("document_ids", documentIds);
        body.put("reason", reason);
        return body;
    }

    Map<String, Object> signerContact(CreateSignerPayload payload) {
        if (payload == null) throw new ValidationException("Signer payload is required");
        requireValue(payload.getFullName(), "Signer full name");
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("full_name", payload.getFullName());
        if (payload.getEmail() != null && !payload.getEmail().isBlank()) {
            body.put("email", requireEmail(payload.getEmail(), "Signer email"));
        }
        if (payload.getWhatsappPhoneNumber() != null && !payload.getWhatsappPhoneNumber().isBlank()) {
            body.put("whatsapp_phone_number", payload.getWhatsappPhoneNumber());
        }
        return body;
    }

    static void validateSignerMethods(String verification, List<String> notifications, Boolean embedded) {
        if (Boolean.TRUE.equals(embedded) && ("DigitalCertificate".equals(verification)
                || "IdDocumentFaceMatchBasic".equals(verification))) {
            throw new ValidationException("Embedded signing requires Email or Whatsapp verification");
        }
        if (notifications == null || notifications.isEmpty()) return;
        String channel = notifications.getFirst();
        if (notifications.size() != 1 || !("Email".equals(channel) || "Whatsapp".equals(channel))) {
            throw new ValidationException("Choose one notification channel: Email or Whatsapp");
        }
        if (("Email".equals(verification) || "Whatsapp".equals(verification)) && !channel.equals(verification)) {
            throw new ValidationException("Notification channel must match Email or Whatsapp verification");
        }
    }

    static String assignmentMethod(String method, List<?> entries, boolean entriesRequired) {
        if (method == null) return "virtual";
        if (!"virtual".equals(method) && !"collect".equals(method)) {
            throw new ValidationException("Assignment method must be 'virtual' or 'collect'");
        }
        if (entriesRequired && "collect".equals(method) && (entries == null || entries.isEmpty())) {
            throw new ValidationException("At least one collect entry is required");
        }
        return method;
    }

    static void validateCreditCeiling(java.math.BigDecimal ceiling) {
        if (ceiling != null && ceiling.signum() < 0) {
            throw new ValidationException("Credit ceiling must be non-negative");
        }
    }

    /**
     * Validates a signer's decline reason: required and at most 2000 characters.
     *
     * @param declineReason decline reason to validate
     * @throws ValidationException when the reason is absent, blank, or too long
     */
    protected static void requireDeclineReason(String declineReason) {
        requireValue(declineReason, "Decline reason");
        if (declineReason.length() > MAX_DECLINE_REASON_LENGTH) {
            throw new ValidationException(
                    "Decline reason must be at most " + MAX_DECLINE_REASON_LENGTH + " characters");
        }
    }

    /**
     * Executes a GET request without query parameters and unwraps its JSON {@code data}.
     *
     * @param <T> response model type
     * @param path API path beginning with {@code /}
     * @param dataType response model class
     * @return unwrapped response data, or {@code null} for null/empty data
     */
    protected <T> T httpGet(String path, Class<T> dataType) {
        return httpGet(path, Collections.emptyMap(), dataType);
    }

    /**
     * Executes a GET request and unwraps its JSON {@code data}.
     *
     * @param <T> response model type
     * @param path API path beginning with {@code /}
     * @param queryParams query parameters; {@code null} values are omitted
     * @param dataType response model class
     * @return unwrapped response data, or {@code null} for null/empty data
     */
    protected <T> T httpGet(String path, Map<String, String> queryParams, Class<T> dataType) {
        Request request = buildGetRequest(path, queryParams);
        return execute(request, MAPPER.getTypeFactory().constructType(dataType));
    }

    /**
     * Executes a GET request for a generic response type without query parameters.
     *
     * @param <T> response type
     * @param path API path beginning with {@code /}
     * @param typeRef generic response type reference
     * @return unwrapped response data, or {@code null} for null/empty data
     */
    protected <T> T httpGet(String path, TypeReference<T> typeRef) {
        Request request = buildGetRequest(path, Collections.emptyMap());
        return execute(request, MAPPER.getTypeFactory().constructType(typeRef));
    }

    /**
     * Executes a GET request for a generic response type.
     *
     * @param <T> response type
     * @param path API path beginning with {@code /}
     * @param queryParams query parameters; {@code null} values are omitted
     * @param typeRef generic response type reference
     * @return unwrapped response data, or {@code null} for null/empty data
     */
    protected <T> T httpGet(String path, Map<String, String> queryParams, TypeReference<T> typeRef) {
        Request request = buildGetRequest(path, queryParams);
        return execute(request, MAPPER.getTypeFactory().constructType(typeRef));
    }

    /**
     * Executes a JSON POST without query parameters.
     *
     * @param <T> response model type
     * @param path API path beginning with {@code /}
     * @param body request body serialized as JSON, a prebuilt {@link RequestBody} sent as-is, or {@code null}
     *        for an empty body
     * @param dataType response model class
     * @return unwrapped response data, or {@code null} for null/empty data
     */
    protected <T> T httpPost(String path, Object body, Class<T> dataType) {
        Request request = buildRequest("POST", path, body);
        return execute(request, MAPPER.getTypeFactory().constructType(dataType));
    }

    /**
     * Executes a JSON POST with query parameters.
     *
     * @param <T> response model type
     * @param path API path beginning with {@code /}
     * @param body request body, or {@code null} for an empty body
     * @param dataType response model class
     * @param queryParams query parameters; {@code null} values are omitted
     * @return unwrapped response data, or {@code null} for null/empty data
     */
    protected <T> T httpPost(String path, Object body, Class<T> dataType, Map<String, String> queryParams) {
        Request request = buildRequest("POST", path, body, queryParams);
        return execute(request, MAPPER.getTypeFactory().constructType(dataType));
    }

    /**
     * Executes a JSON POST for a generic response type.
     *
     * @param <T> response type
     * @param path API path beginning with {@code /}
     * @param body request body, or {@code null} for an empty body
     * @param typeRef generic response type reference
     * @param queryParams query parameters; {@code null} values are omitted
     * @return unwrapped response data, or {@code null} for null/empty data
     */
    protected <T> T httpPost(String path, Object body, TypeReference<T> typeRef, Map<String, String> queryParams) {
        Request request = buildRequest("POST", path, body, queryParams);
        return execute(request, MAPPER.getTypeFactory().constructType(typeRef));
    }

    /**
     * Executes a JSON PUT without query parameters.
     *
     * @param <T> response model type
     * @param path API path beginning with {@code /}
     * @param body request body, or {@code null} for an empty body
     * @param dataType response model class
     * @return unwrapped response data, or {@code null} for null/empty data
     */
    protected <T> T httpPut(String path, Object body, Class<T> dataType) {
        Request request = buildRequest("PUT", path, body);
        return execute(request, MAPPER.getTypeFactory().constructType(dataType));
    }

    /**
     * Executes a JSON PUT with query parameters.
     *
     * @param <T> response model type
     * @param path API path beginning with {@code /}
     * @param body request body, or {@code null} for an empty body
     * @param dataType response model class
     * @param queryParams query parameters; {@code null} values are omitted
     * @return unwrapped response data, or {@code null} for null/empty data
     */
    protected <T> T httpPut(String path, Object body, Class<T> dataType, Map<String, String> queryParams) {
        Request request = buildRequest("PUT", path, body, queryParams);
        return execute(request, MAPPER.getTypeFactory().constructType(dataType));
    }

    /**
     * Executes a JSON PUT for a generic response type.
     *
     * @param <T> response type
     * @param path API path beginning with {@code /}
     * @param body request body, or {@code null} for an empty body
     * @param typeRef generic response type reference
     * @param queryParams query parameters; {@code null} values are omitted
     * @return unwrapped response data, or {@code null} for null/empty data
     */
    protected <T> T httpPut(String path, Object body, TypeReference<T> typeRef, Map<String, String> queryParams) {
        Request request = buildRequest("PUT", path, body, queryParams);
        return execute(request, MAPPER.getTypeFactory().constructType(typeRef));
    }

    /**
     * Executes a JSON PATCH without query parameters.
     *
     * @param <T> response model type
     * @param path API path beginning with {@code /}
     * @param body request body, or {@code null} for an empty body
     * @param dataType response model class
     * @return unwrapped response data, or {@code null} for null/empty data
     */
    protected <T> T httpPatch(String path, Object body, Class<T> dataType) {
        Request request = buildRequest("PATCH", path, body);
        return execute(request, MAPPER.getTypeFactory().constructType(dataType));
    }

    /**
     * Executes a DELETE without query parameters and validates its success response.
     *
     * @param path API path beginning with {@code /}
     */
    protected void httpDelete(String path) {
        Request request = buildRequest("DELETE", path, null);
        executeVoid(request);
    }

    /**
     * Executes a DELETE carrying a JSON request body.
     *
     * @param path API path beginning with {@code /}
     * @param body request body
     */
    protected void httpDeleteBody(String path, Object body) {
        executeVoid(buildRequest("DELETE", path, body));
    }

    /**
     * Executes a DELETE carrying a JSON request body and unwraps its JSON {@code data}.
     *
     * @param <T> response model type
     * @param path API path beginning with {@code /}
     * @param body request body
     * @param dataType response model class
     * @return unwrapped response data, or {@code null} for null/empty data
     */
    protected <T> T httpDelete(String path, Object body, Class<T> dataType) {
        return execute(buildRequest("DELETE", path, body), MAPPER.getTypeFactory().constructType(dataType));
    }

    /**
     * Executes a DELETE and unwraps a generic JSON response.
     *
     * @param <T> response type
     * @param path API path beginning with {@code /}
     * @param typeRef generic response type reference
     * @return unwrapped response data, or {@code null} for null/empty data
     */
    protected <T> T httpDelete(String path, TypeReference<T> typeRef) {
        Request request = buildRequest("DELETE", path, null);
        return execute(request, MAPPER.getTypeFactory().constructType(typeRef));
    }

    /**
     * Executes a DELETE with query parameters and unwraps a generic JSON response.
     *
     * @param <T> response type
     * @param path API path beginning with {@code /}
     * @param typeRef generic response type reference
     * @param queryParams query parameters; {@code null} values are omitted
     * @return unwrapped response data, or {@code null} for null/empty data
     */
    protected <T> T httpDelete(String path, TypeReference<T> typeRef, Map<String, String> queryParams) {
        Request request = buildRequest("DELETE", path, null, queryParams);
        return execute(request, MAPPER.getTypeFactory().constructType(typeRef));
    }

    /**
     * Executes a JSON POST without query parameters and validates its success response.
     *
     * @param path API path beginning with {@code /}
     * @param body request body serialized as JSON, a prebuilt {@link RequestBody} sent as-is, or {@code null}
     *        for an empty body
     */
    protected void httpPostVoid(String path, Object body) {
        executeVoid(buildRequest("POST", path, body));
    }

    /**
     * Executes a JSON POST with query parameters and validates its success response.
     *
     * @param path API path beginning with {@code /}
     * @param body request body, or {@code null} for an empty body
     * @param queryParams query parameters; {@code null} values are omitted
     */
    protected void httpPostVoid(String path, Object body, Map<String, String> queryParams) {
        executeVoid(buildRequest("POST", path, body, queryParams));
    }

    /**
     * Executes a JSON PUT with query parameters and validates its success response.
     *
     * @param path API path beginning with {@code /}
     * @param body request body, or {@code null} for an empty body
     * @param queryParams query parameters; {@code null} values are omitted
     */
    protected void httpPutVoid(String path, Object body, Map<String, String> queryParams) {
        executeVoid(buildRequest("PUT", path, body, queryParams));
    }

    /**
     * Executes a GET against a fully-qualified URL instead of a path under {@link #baseUrl}. It exists for the
     * RFC 8615 {@code /.well-known/} documents the API publishes at its host root, outside the {@code /v1}
     * prefix; every other request belongs on a path-based helper.
     *
     * @param <T> response model type
     * @param url absolute request URL
     * @param dataType response model class
     * @return unwrapped response data, or {@code null} for null/empty data
     */
    protected <T> T httpGetAbsolute(String url, Class<T> dataType) {
        Request request = new Request.Builder().url(url).get().build();
        return execute(request, MAPPER.getTypeFactory().constructType(dataType));
    }

    /**
     * Executes a binary GET without query parameters.
     *
     * @param path API path beginning with {@code /}
     * @return raw response bytes, never {@code null}
     */
    protected byte[] httpGetBinary(String path) {
        return httpGetBinary(path, Collections.emptyMap());
    }

    /**
     * Executes a binary GET with query parameters.
     *
     * @param path API path beginning with {@code /}
     * @param queryParams query parameters; {@code null} values are omitted
     * @return raw response bytes, never {@code null}
     */
    protected byte[] httpGetBinary(String path, Map<String, String> queryParams) {
        Request request = buildGetRequest(path, queryParams);
        return executeBinary(request);
    }

    /**
     * Executes a paginated GET with query parameters.
     *
     * @param <T> list item model type
     * @param path API path beginning with {@code /}
     * @param queryParams query parameters; {@code null} values are omitted
     * @param itemType list item model class
     * @return page data and parsed pagination headers
     */
    protected <T> PaginatedResult<T> httpGetList(String path, Map<String, String> queryParams, Class<T> itemType) {
        Request request = buildGetRequest(path, queryParams);
        JavaType listType = MAPPER.getTypeFactory().constructCollectionType(List.class, itemType);
        return executeList(request, listType);
    }

    private Request buildGetRequest(String path, Map<String, String> queryParams) {
        return new Request.Builder().url(buildUrl(path, queryParams)).get().build();
    }

    private HttpUrl buildUrl(String path, Map<String, String> queryParams) {
        if (path == null || !path.startsWith("/")) {
            throw new ValidationException("API path must begin with '/'");
        }
        HttpUrl base = HttpUrl.get(baseUrl + path);
        Map<String, String> normalizedParams = normalizeQueryParams(queryParams);
        if (normalizedParams.isEmpty()) {
            return base;
        }
        HttpUrl.Builder builder = base.newBuilder();
        normalizedParams.forEach(builder::addQueryParameter);
        return builder.build();
    }

    private Map<String, String> normalizeQueryParams(Map<String, String> queryParams) {
        if (queryParams == null || queryParams.isEmpty()) {
            return Collections.emptyMap();
        }

        Map<String, String> normalized = new HashMap<>();
        for (Map.Entry<String, String> entry : queryParams.entrySet()) {
            if (entry.getValue() == null) {
                continue;
            }
            String key = normalizeQueryParamName(entry.getKey());
            normalized.put(key, entry.getValue());
        }
        return normalized;
    }

    private String normalizeQueryParamName(String key) {
        if ("per_page".equals(key) || "perPage".equals(key)) {
            return "per-page";
        }
        return key;
    }

    private Request buildRequest(String method, String path, Object body) {
        return buildRequest(method, path, body, Collections.emptyMap());
    }

    private Request buildRequest(String method, String path, Object body, Map<String, String> queryParams) {
        RequestBody requestBody = null;
        if (body instanceof RequestBody prebuilt) {
            // Already encoded, e.g. the form body the OAuth endpoints take; sent as-is rather than as JSON.
            requestBody = prebuilt;
        } else if (body != null) {
            try {
                String json = MAPPER.writeValueAsString(body);
                requestBody = RequestBody.create(json, JSON);
            } catch (Exception e) {
                throw new ValidationException("Failed to serialize request body: " + e.getMessage(), e);
            }
        } else if ("POST".equals(method) || "PUT".equals(method) || "PATCH".equals(method)) {
            requestBody = RequestBody.create("", JSON);
        }
        return new Request.Builder()
                .url(buildUrl(path, queryParams))
                .method(method, requestBody)
                .build();
    }

    private Response executeRequest(Request request) throws IOException {
        if ("GET".equals(request.method()) || "HEAD".equals(request.method()) || "OPTIONS".equals(request.method())) {
            return httpClient.newCall(request).execute();
        }
        // A bodyless mutation still gets an empty one-shot body: OkHttp's follow-up logic replays requests
        // it considers replayable (e.g. after HTTP 503 with Retry-After: 0), and one-shot bodies are exempt.
        RequestBody body = request.body() != null
                ? request.body() : RequestBody.create(new byte[0], (MediaType) null);
        return mutationClient.newCall(request.newBuilder().method(request.method(), sendOnce(body)).build()).execute();
    }

    /**
     * Prevents OkHttp from replaying a mutating body, including after HTTP 503 with {@code Retry-After: 0}.
     *
     * @param body encoded request body
     * @return body that can be transmitted at most once
     */
    private static RequestBody sendOnce(RequestBody body) {
        if (body.isOneShot()) {
            return body;
        }
        return new RequestBody() {
            @Override public MediaType contentType() { return body.contentType(); }
            @Override public long contentLength() throws IOException { return body.contentLength(); }
            @Override public void writeTo(BufferedSink sink) throws IOException { body.writeTo(sink); }
            @Override public boolean isOneShot() { return true; }
        };
    }

    /** Reads one response; may throw {@link ApiException}, which {@link #send} decorates with response hints. */
    @FunctionalInterface
    private interface ResponseHandler<R> {
        R handle(Response response) throws IOException;
    }

    private <R> R send(Request request, ResponseHandler<R> handler) {
        try (Response response = executeRequest(request)) {
            try {
                return handler.handle(response);
            } catch (ApiException e) {
                throw attachResponseHints(e, response);
            }
        } catch (IOException e) {
            throw new NetworkException("Network error: " + e.getMessage(), e);
        }
    }

    private <T> T execute(Request request, JavaType dataType) {
        return send(request, response -> parseEnvelope(response.body().string(), response.code(), dataType));
    }

    private void executeVoid(Request request) {
        send(request, response -> {
            throwIfFailure(response.body().string(), response.code());
            return null;
        });
    }

    private byte[] executeBinary(Request request) {
        return send(request, response -> {
            MediaType type = response.body().contentType();
            String mime = type == null ? "" : (type.type() + "/" + type.subtype()).toLowerCase(Locale.ROOT);
            if ("text/html".equals(mime) || "application/xhtml+xml".equals(mime)) {
                throw new ApiException(response.code(),
                        "Expected a binary artifact but received an HTML page; the download link may have expired",
                        null);
            }
            // A real artifact is never JSON: a JSON body (an error envelope under HTTP 200) or an HTTP error
            // status goes through envelope inspection instead of being returned as the artifact.
            boolean json = "application/json".equals(mime) || mime.startsWith("application/") && mime.endsWith("+json");
            if (json || !response.isSuccessful()) {
                String body = response.body().string();
                throwIfFailure(body, response.code());
                throw new ApiException(response.code(), "Expected a binary response but received JSON", body);
            }
            return response.body().bytes();
        });
    }

    private <T> PaginatedResult<T> executeList(Request request, JavaType listType) {
        return send(request, response -> {
            List<T> data = parseEnvelope(response.body().string(), response.code(), listType);
            return new PaginatedResult<>(orEmpty(data), parsePaginationMeta(response));
        });
    }

    /**
     * Throws when a void/binary response failed. The API can return an error envelope ({@code status >= 400})
     * under HTTP 2xx, so a non-blank body is inspected even when the HTTP status is a success.
     */
    private void throwIfFailure(String body, int httpStatus) {
        if (!body.isBlank()) {
            throwIfEnvelopeError(body, httpStatus);
        }
        if (httpStatus < 200 || httpStatus >= 300) {
            throw new ApiException(httpStatus);
        }
    }

    /**
     * Copies the server's response-header hints into the exception.
     *
     * <p>The {@code X-Rate-Limit-*} headers are attached whenever present. The retry hint is attached only
     * for retryable statuses (HTTP 429 / 503): the {@code X-Rate-Limit-Reset} header is present on virtually
     * every response (including successful ones and permanent 4xx errors), so attaching it unconditionally as
     * a retry hint would wrongly signal that a permanent 400/401 is worth retrying. Reads {@code Retry-After} first, then falls back to {@code X-Rate-Limit-Reset}; only the
     * delta-seconds form is surfaced (an HTTP-date {@code Retry-After} is ignored).</p>
     *
     * <p>On a 401/403 the {@code WWW-Authenticate} challenge is parsed for the OAuth error code and, for
     * {@code insufficient_scope}, the scope it names. A code already read from the response body wins, since
     * the body is the more specific source. Header lookup is case-insensitive (OkHttp).</p>
     */
    private ApiException attachResponseHints(ApiException e, Response response) {
        e = e.withRateLimit(parseInt(response.header("X-Rate-Limit-Limit")),
                parseInt(response.header("X-Rate-Limit-Remaining")),
                parseInt(response.header("X-Rate-Limit-Reset")));
        if (e.getStatusCode() == 429 || e.getStatusCode() == 503) {
            Integer seconds = parseInt(response.header("Retry-After"));
            if (seconds == null) {
                seconds = parseInt(response.header("X-Rate-Limit-Reset"));
            }
            if (seconds != null) {
                e = e.withRetryAfterSeconds(seconds);
            }
        }
        if (e.getStatusCode() == 401 || e.getStatusCode() == 403) {
            String challenge = response.header("WWW-Authenticate");
            String error = challengeParameter(challenge, "error");
            if (error != null && (e.getOAuthError() == null || error.equals(e.getOAuthError()))) {
                e = e.withOAuthChallenge(error, challengeParameter(challenge, "scope"));
            }
        }
        return e;
    }

    /** Reads one {@code name="value"} parameter out of an RFC 6750 {@code WWW-Authenticate} challenge. */
    private static String challengeParameter(String header, String name) {
        if (header == null || header.isBlank()) {
            return null;
        }
        Matcher matcher = CHALLENGE_PARAMETER.matcher(header);
        while (matcher.find()) {
            if (name.equals(matcher.group(1))) {
                return matcher.group(2);
            }
        }
        return null;
    }

    @SuppressWarnings("unchecked")
    private <T> T parseEnvelope(String json, int httpStatus, JavaType dataType) {
        if (json == null || json.isBlank()) {
            if (httpStatus < 200 || httpStatus >= 300) {
                throw new ApiException(httpStatus);
            }
            return null;
        }
        try {
            JsonNode root = MAPPER.readTree(json);
            if (root.has("status") && root.get("status").isNumber()) {
                int envelopeStatus = root.get("status").asInt();
                String message = errorMessage(root);
                if (envelopeStatus >= 400) {
                    throw responseFailure(new ApiException(envelopeStatus, message, json), root);
                }
                if (httpStatus < 200 || httpStatus >= 300) {
                    throw responseFailure(new ApiException(httpStatus, message, json), root);
                }
                if (root.has("data")) {
                    JsonNode dataNode = root.get("data");
                    if (dataNode.isNull()) {
                        return null;
                    }
                    return MAPPER.convertValue(dataNode, dataType);
                }
                return null;
            }
            if (httpStatus < 200 || httpStatus >= 300) {
                throw responseFailure(new ApiException(httpStatus, errorMessage(root), json), root);
            }
            return MAPPER.convertValue(root, dataType);
        } catch (ApiException e) {
            throw e;
        } catch (Exception e) {
            if (httpStatus < 200 || httpStatus >= 300) {
                throw new ApiException(httpStatus, null, json);
            }
            throw new NetworkException("Failed to parse response: " + e.getMessage(), e);
        }
    }

    /**
     * Inspects a response body used by the void/binary paths and throws an {@link ApiException} when it
     * represents an error — either an envelope whose {@code status >= 400} (even under an HTTP 2xx status) or a
     * non-envelope body accompanied by an HTTP error status. Returns normally when the body is a successful
     * envelope or non-error content, so callers can treat the response as a success.
     */
    private void throwIfEnvelopeError(String json, int httpStatus) {
        Integer envelopeStatus = null;
        String message = null;
        JsonNode root = null;
        try {
            root = MAPPER.readTree(json);
            if (root.has("status") && root.get("status").isNumber()) {
                envelopeStatus = root.get("status").asInt();
            }
            message = errorMessage(root);
        } catch (Exception ignored) {
            // Not JSON (e.g. a plain-text error) — fall through to the HTTP-status check below.
        }
        if (envelopeStatus != null && envelopeStatus >= 400) {
            throw responseFailure(new ApiException(envelopeStatus, message, json), root);
        }
        if (httpStatus < 200 || httpStatus >= 300) {
            throw responseFailure(new ApiException(httpStatus, message, json), root);
        }
    }

    /**
     * Reads the human-readable failure text a body carries. The platform envelope uses {@code message}; the
     * OAuth endpoints answer with the flat RFC 6749 {@code {error, error_description}} object instead, so both
     * spellings are honoured and neither loses the server's explanation.
     */
    private static String errorMessage(JsonNode root) {
        for (String key : ERROR_MESSAGE_KEYS) {
            String value = textOrNull(root, key);
            if (value != null) {
                return value;
            }
        }
        return null;
    }

    /** Preserves textual API codes, field errors and the RFC 6749 error code on every response path. */
    private static ApiException responseFailure(ApiException failure, JsonNode root) {
        failure.withCode(textOrNull(root, "code"));
        if (root != null && root.path("errors").isArray()) {
            List<ApiException.FieldError> errors = new ArrayList<>();
            for (JsonNode entry : root.get("errors")) {
                errors.add(new ApiException.FieldError(
                        textOrNull(entry, "field"), textOrNull(entry, "code"), textOrNull(entry, "message")));
            }
            failure.withErrors(errors);
        }
        String error = root != null ? textOrNull(root, "error") : null;
        return error != null ? failure.withOAuthChallenge(error, null) : failure;
    }

    private static String textOrNull(JsonNode root, String field) {
        JsonNode node = root != null ? root.get(field) : null;
        if (node == null || !node.isTextual()) {
            return null;
        }
        String value = node.asText();
        return value.isBlank() ? null : value;
    }

    private PaginationMeta parsePaginationMeta(Response response) {
        String currentPageStr = response.header("x-pagination-current-page");
        String perPageStr = response.header("x-pagination-per-page");
        String totalStr = response.header("x-pagination-total-count");
        String lastPageStr = response.header("x-pagination-page-count");

        if (currentPageStr == null && perPageStr == null && totalStr == null && lastPageStr == null) {
            return null;
        }

        PaginationMeta meta = new PaginationMeta();
        meta.setCurrentPage(parseInt(currentPageStr));
        meta.setPerPage(parseInt(perPageStr));
        meta.setTotal(parseInt(totalStr));
        meta.setLastPage(parseInt(lastPageStr));
        return meta;
    }

    private Integer parseInt(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        try {
            return Integer.parseInt(value.trim());
        } catch (NumberFormatException e) {
            return null;
        }
    }

    /**
     * Normalizes an array-shaped {@code data} payload. The API returns a JSON array for collection endpoints
     * but sends {@code "data": null} when the collection is empty, so every list-returning resource method
     * routes its result through this to guarantee a non-null return.
     *
     * @param <T> list item type
     * @param list parsed response list, or {@code null}
     * @return the supplied list, or an immutable empty list when it was {@code null}
     */
    protected static <T> List<T> orEmpty(List<T> list) {
        return list != null ? list : List.of();
    }

    /**
     * Builds the query map authorizing a signer-facing request with the signer's access code. The client sends
     * no workspace credentials on a request carrying this parameter, so the code alone authenticates it.
     *
     * @param signerAccessCode required signer access code
     * @return single-entry query map keyed by {@link #SIGNER_ACCESS_CODE}
     * @throws ValidationException when the access code is absent or blank
     */
    protected Map<String, String> signerAccessCodeQuery(String signerAccessCode) {
        if (signerAccessCode == null || signerAccessCode.isBlank()) {
            throw new ValidationException("Signer access code is required");
        }
        return Map.of(SIGNER_ACCESS_CODE, signerAccessCode);
    }

    Map<String, String> signingQuery(String signerAccessCode, boolean scrolledToEnd) {
        Map<String, String> credentials = signerAccessCodeQuery(signerAccessCode);
        if (!scrolledToEnd) return credentials;
        Map<String, String> query = new HashMap<>(credentials);
        query.put("scrolled_to_end", "true");
        return query;
    }

    /**
     * Builds string query parameters from alternating keys and values, omitting null values.
     *
     * @param keyValues alternating {@link String} keys and arbitrary values
     * @return mutable query-parameter map
     * @throws IllegalArgumentException when an odd number of arguments is supplied
     * @throws ClassCastException when a key is not a {@link String}
     */
    protected Map<String, String> queryParams(Object... keyValues) {
        if (keyValues.length % 2 != 0) {
            throw new IllegalArgumentException("Key-value pairs must be even");
        }
        Map<String, String> params = new HashMap<>();
        for (int i = 0; i < keyValues.length; i += 2) {
            String key = (String) keyValues[i];
            Object value = keyValues[i + 1];
            if (value != null) {
                params.put(key, String.valueOf(value));
            }
        }
        return params;
    }

    /**
     * Sends a creation with an optional idempotency header, without enabling retries.
     * @param path API path
     * @param body creation payload
     * @param dataType response class
     * @param idempotencyKey optional server-side creation key
     * @param <T> response type
     * @return unwrapped response
     */
    protected <T> T httpPostIdempotent(String path, Object body, Class<T> dataType, String idempotencyKey) {
        return httpPostIdempotent(path, body, dataType, idempotencyKey, Collections.emptyMap());
    }

    /**
     * Sends a creation with an optional idempotency header and query parameters, without enabling retries.
     * @param path API path
     * @param body creation payload
     * @param dataType response class
     * @param idempotencyKey optional server-side creation key
     * @param queryParams query parameters
     * @param <T> response type
     * @return unwrapped response
     */
    protected <T> T httpPostIdempotent(String path, Object body, Class<T> dataType, String idempotencyKey,
            Map<String, String> queryParams) {
        Request.Builder request = buildRequest("POST", path, body, queryParams).newBuilder();
        if (idempotencyKey != null && !idempotencyKey.isEmpty()) {
            // Dropping or trimming a malformed key would send a creation that cannot be recovered with it.
            if (!idempotencyKey.equals(idempotencyKey.strip())
                    || idempotencyKey.chars().anyMatch(c -> c < 32 || c > 126)) {
                throw new ValidationException(
                        "Idempotency key must be printable ASCII without leading or trailing spaces");
            }
            request.header("Idempotency-Key", idempotencyKey);
        }
        return execute(request.build(), MAPPER.constructType(dataType));
    }

    /**
     * Reads either an object result or the API's empty success array.
     * @param data unwrapped response
     * @param dataType legacy object response type
     * @param <T> response type
     * @return object response, or null for an empty result
     */
    protected static <T> T optionalObjectResult(JsonNode data, Class<T> dataType) {
        if (data == null || data.isNull() || (data.isArray() && data.isEmpty())) return null;
        try {
            return MAPPER.treeToValue(data, dataType);
        } catch (JsonProcessingException e) {
            throw new NetworkException("Unexpected response shape", e);
        }
    }
}
