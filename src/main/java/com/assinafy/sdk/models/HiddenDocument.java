package com.assinafy.sdk.models;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * Document hidden by retention and still eligible for restoration.
 * @param id document identifier
 * @param name stored name, or null
 * @param hiddenOn hiding date (YYYY-MM-DD)
 * @param erasesOn scheduled erasure date (YYYY-MM-DD)
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record HiddenDocument(
        String id,
        String name,
        @JsonProperty("hidden_on") String hiddenOn,
        @JsonProperty("erases_on") String erasesOn) {}
