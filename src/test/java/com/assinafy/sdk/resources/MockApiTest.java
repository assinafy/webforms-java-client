package com.assinafy.sdk.resources;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import okhttp3.mockwebserver.MockResponse;
import okhttp3.mockwebserver.MockWebServer;
import okhttp3.mockwebserver.RecordedRequest;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;

import java.io.IOException;
import java.util.Map;

/** Runs a mock API server around each test and builds enveloped responses for it. */
abstract class MockApiTest {

    static final ObjectMapper MAPPER = new ObjectMapper();
    MockWebServer server;

    @BeforeEach
    void startServer() throws IOException {
        server = new MockWebServer();
        server.start();
    }

    @AfterEach
    void stopServer() throws IOException {
        server.shutdown();
    }

    static MockResponse okJson(Object data) throws IOException {
        return new MockResponse().setHeader("Content-Type", "application/json")
                .setBody(MAPPER.writeValueAsString(Map.of("status", 200, "data", data)));
    }

    void ok(String data) throws IOException {
        server.enqueue(okJson(MAPPER.readTree(data)));
    }

    static JsonNode body(RecordedRequest request) throws IOException {
        return MAPPER.readTree(request.getBody().readUtf8());
    }
}
