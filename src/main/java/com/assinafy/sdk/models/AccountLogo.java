package com.assinafy.sdk.models;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * Metadata returned after uploading a workspace logo.
 * @param mimeType stored media type, or null
 * @param version stored file version
 * @param updatedAt ISO 8601 modification time, or null
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record AccountLogo(
        @JsonProperty("mime_type") String mimeType,
        long version,
        @JsonProperty("updated_at") String updatedAt) {}
