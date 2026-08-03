package com.bedwarsbot.logging;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/** Schema-versioned, credential-free session metadata. */
public final class SessionMetadata {
    public static final int SCHEMA_VERSION = 1;
    private static final Gson GSON = new GsonBuilder().disableHtmlEscaping().setPrettyPrinting().create();

    public final int schemaVersion;
    public final String sessionId;
    public final String startedAtUtc;
    public final String buildVersion;
    public final String gitCommit;
    public final String modelVersion;
    public final String minecraftVersion;
    public final String forgeVersion;
    public final String complianceProfile;
    public final String testingContext;
    public final Map<String, Object> configuration;

    public SessionMetadata(String sessionId,
                           String startedAtUtc,
                           String buildVersion,
                           String gitCommit,
                           String modelVersion,
                           String minecraftVersion,
                           String forgeVersion,
                           String complianceProfile,
                           String testingContext,
                           Map<String, Object> configuration) {
        this.schemaVersion = SCHEMA_VERSION;
        this.sessionId = sessionId;
        this.startedAtUtc = startedAtUtc;
        this.buildVersion = safe(buildVersion);
        this.gitCommit = safe(gitCommit);
        this.modelVersion = safe(modelVersion);
        this.minecraftVersion = safe(minecraftVersion);
        this.forgeVersion = safe(forgeVersion);
        this.complianceProfile = safe(complianceProfile);
        this.testingContext = safe(testingContext);
        Map<String, Object> copy = configuration == null
            ? new LinkedHashMap<String, Object>()
            : new LinkedHashMap<>(configuration);
        this.configuration = Collections.unmodifiableMap(copy);
    }

    public String toJson() {
        return GSON.toJson(this);
    }

    public static SessionMetadata fromJson(String json) {
        return GSON.fromJson(json, SessionMetadata.class);
    }

    private static String safe(String value) {
        return value == null || value.trim().isEmpty() ? "unknown" : value.trim();
    }
}
