package com.assinafy.sdk.models;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

/**
 * Workspace policy for finished documents. A null period explicitly disables automatic hiding.
 * @param period P3M, P6M, P12M, P24M, P60M or null
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record DocumentRetentionSetting(String period) {}
