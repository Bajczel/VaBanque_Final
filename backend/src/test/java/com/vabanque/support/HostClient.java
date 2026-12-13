package com.vabanque.support;

import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

/** A browser-like REST client for tests: keeps cookies (session, XSRF-TOKEN) and sends the CSRF header. */
public class HostClient {

    public static final String PASSWORD = "tajne-haslo-123";

    private final TestRestTemplate rest;
    private final Map<String, String> cookies = new LinkedHashMap<>();

    public HostClient(TestRestTemplate rest) {
        this.rest = rest;
        get("/api/auth/session"); // receive the CSRF cookie, like the app does on start
    }

    /** A new host account (unique username), logged in. */
    public static HostClient registered(TestRestTemplate rest) {
        HostClient client = new HostClient(rest);
        String username = "host-" + UUID.randomUUID().toString().substring(0, 8);
        ResponseEntity<JsonNode> response = client.post("/api/auth/register",
                Map.of("username", username, "password", PASSWORD));
        if (response.getStatusCode() != HttpStatus.CREATED) {
            throw new IllegalStateException("Registration failed: " + response);
        }
        return client;
    }

    /** The account that owns the sample boards ("Bajczel"), logged in; registering it installs the samples. */
    public static HostClient sampleOwner(TestRestTemplate rest) {
        return account(rest, SAMPLE_OWNER);
    }

    /** The account {@code username}, registered on first use and logged in. */
    public static HostClient account(TestRestTemplate rest, String username) {
        HostClient client = new HostClient(rest);
        Map<String, String> credentials = Map.of("username", username, "password", PASSWORD);
        if (client.post("/api/auth/register", credentials).getStatusCode() != HttpStatus.CREATED) {
            ResponseEntity<JsonNode> login = client.post("/api/auth/login", credentials);
            if (login.getStatusCode() != HttpStatus.OK) {
                throw new IllegalStateException("Login of the sample owner failed: " + login);
            }
        }
        return client;
    }

    public static final String SAMPLE_OWNER = "Bajczel";

    public ResponseEntity<JsonNode> get(String path) {
        return exchange(HttpMethod.GET, path, null);
    }

    public ResponseEntity<JsonNode> post(String path, Object body) {
        return exchange(HttpMethod.POST, path, body);
    }

    public ResponseEntity<JsonNode> put(String path, Object body) {
        return exchange(HttpMethod.PUT, path, body);
    }

    public ResponseEntity<JsonNode> delete(String path) {
        return exchange(HttpMethod.DELETE, path, null);
    }

    /** The Cookie header a browser of this host would send (e.g. on the WebSocket handshake). */
    public String cookieHeader() {
        return cookies.entrySet().stream()
                .map(e -> e.getKey() + "=" + e.getValue()).collect(Collectors.joining("; "));
    }

    public void forgetCsrfToken() {
        cookies.remove("XSRF-TOKEN");
    }

    public ResponseEntity<JsonNode> exchange(HttpMethod method, String path, Object body) {
        HttpHeaders headers = new HttpHeaders();
        if (!cookies.isEmpty()) {
            headers.add(HttpHeaders.COOKIE, cookieHeader());
        }
        String csrf = cookies.get("XSRF-TOKEN");
        if (csrf != null) {
            headers.add("X-XSRF-TOKEN", csrf);
        }
        if (body != null) {
            headers.setContentType(MediaType.APPLICATION_JSON);
        }
        ResponseEntity<JsonNode> response = rest.exchange(path, method, new HttpEntity<>(body, headers), JsonNode.class);
        List<String> setCookies = response.getHeaders().getOrDefault(HttpHeaders.SET_COOKIE, List.of());
        for (String setCookie : setCookies) {
            String pair = setCookie.split(";", 2)[0];
            int eq = pair.indexOf('=');
            String name = pair.substring(0, eq).strip();
            String value = pair.substring(eq + 1).strip();
            if (value.isEmpty() || setCookie.contains("Max-Age=0")) {
                cookies.remove(name);
            } else {
                cookies.put(name, value);
            }
        }
        return response;
    }
}
