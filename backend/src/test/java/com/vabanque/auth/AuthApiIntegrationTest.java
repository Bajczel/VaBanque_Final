package com.vabanque.auth;

import com.fasterxml.jackson.databind.JsonNode;
import com.vabanque.support.HostClient;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.test.context.ActiveProfiles;

import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
class AuthApiIntegrationTest {

    @Autowired
    TestRestTemplate rest;

    @Test
    void apiRequiresLogin() {
        HostClient anonymous = new HostClient(rest);

        ResponseEntity<JsonNode> boards = anonymous.get("/api/boards");
        ResponseEntity<JsonNode> room = anonymous.post("/api/rooms", Map.of("boardId", UUID.randomUUID()));

        assertThat(boards.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
        assertThat(boards.getBody().get("code").asText()).isEqualTo("NOT_AUTHENTICATED");
        assertThat(room.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
        assertThat(anonymous.get("/api/auth/session").getBody().get("user").isNull()).isTrue();
    }

    @Test
    void registerLogOutAndLogInAgain() {
        String username = unique("Ania");
        HostClient client = new HostClient(rest);

        ResponseEntity<JsonNode> registered = client.post("/api/auth/register",
                Map.of("username", username, "password", HostClient.PASSWORD));
        assertThat(registered.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        assertThat(client.get("/api/auth/session").getBody().at("/user/username").asText()).isEqualTo(username);
        assertThat(client.get("/api/boards").getStatusCode()).isEqualTo(HttpStatus.OK);

        assertThat(client.post("/api/auth/logout", null).getStatusCode()).isEqualTo(HttpStatus.NO_CONTENT);
        assertThat(client.get("/api/boards").getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);

        // Username is case-insensitive.
        ResponseEntity<JsonNode> login = client.post("/api/auth/login",
                Map.of("username", username.toUpperCase(), "password", HostClient.PASSWORD));
        assertThat(login.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(login.getBody().get("username").asText()).isEqualTo(username);
        assertThat(client.get("/api/boards").getStatusCode()).isEqualTo(HttpStatus.OK);
    }

    @Test
    void usernameMustBeUniqueRegardlessOfCase() {
        String username = unique("Bartek");
        HostClient first = new HostClient(rest);
        first.post("/api/auth/register", Map.of("username", username, "password", HostClient.PASSWORD));

        ResponseEntity<JsonNode> second = new HostClient(rest).post("/api/auth/register",
                Map.of("username", username.toLowerCase(), "password", HostClient.PASSWORD));

        assertThat(second.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
        assertThat(second.getBody().get("code").asText()).isEqualTo("USERNAME_TAKEN");
    }

    @Test
    void invalidAccountDataIsRejected() {
        ResponseEntity<JsonNode> response = new HostClient(rest).post("/api/auth/register",
                Map.of("username", "a b", "password", "krótkie"));

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(response.getBody().get("errors")).hasSize(2);
    }

    @Test
    void repeatedWrongPasswordsBlockTheAccountForAWhile() {
        String username = unique("Celina");
        new HostClient(rest).post("/api/auth/register", Map.of("username", username, "password", HostClient.PASSWORD));
        HostClient attacker = new HostClient(rest);

        for (int i = 0; i < LoginThrottle.MAX_FAILURES; i++) {
            ResponseEntity<JsonNode> wrong = attacker.post("/api/auth/login",
                    Map.of("username", username, "password", "zle-haslo-" + i));
            assertThat(wrong.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
            assertThat(wrong.getBody().get("code").asText()).isEqualTo("INVALID_CREDENTIALS");
        }
        ResponseEntity<JsonNode> blocked = attacker.post("/api/auth/login",
                Map.of("username", username, "password", HostClient.PASSWORD));

        assertThat(blocked.getStatusCode()).isEqualTo(HttpStatus.TOO_MANY_REQUESTS);
    }

    @Test
    void unknownUserGetsTheSameAnswerAsAWrongPassword() {
        ResponseEntity<JsonNode> response = new HostClient(rest).post("/api/auth/login",
                Map.of("username", unique("nikt"), "password", "cokolwiek-123"));

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
        assertThat(response.getBody().get("message").asText()).isEqualTo("Nieprawidłowy login lub hasło.");
    }

    @Test
    void changesWithoutTheCsrfTokenAreRejected() {
        HostClient host = HostClient.registered(rest);
        host.forgetCsrfToken();

        ResponseEntity<JsonNode> response = host.post("/api/boards", Map.of("title", "x"));

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
        assertThat(response.getBody().get("code").asText()).isEqualTo("FORBIDDEN");
    }

    private static String unique(String prefix) {
        return prefix + "-" + UUID.randomUUID().toString().substring(0, 6);
    }
}
