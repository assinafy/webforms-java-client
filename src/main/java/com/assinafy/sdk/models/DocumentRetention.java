package com.assinafy.sdk.models;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * Retention status of a single document.
 * @param deletesOn announced hiding date (YYYY-MM-DD), or null when none is pending
 * @param kept whether an owner permanently exempted this document from retention
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record DocumentRetention(@JsonProperty("deletes_on") String deletesOn, boolean kept) {}
