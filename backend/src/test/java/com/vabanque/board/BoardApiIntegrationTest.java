package com.vabanque.board;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.vabanque.support.HostClient;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.test.context.ActiveProfiles;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
class BoardApiIntegrationTest {

    @Autowired
    TestRestTemplate rest;

    @Autowired
    ObjectMapper json;

    HostClient host;

    @BeforeEach
    void logIn() {
        host = HostClient.registered(rest);
    }

    @Test
    void everyoneSeesTheSampleBoardsOfTheirOwner() {
        HostClient.sampleOwner(rest);

        JsonNode samples = samples(host.get("/api/boards").getBody());

        // Exactly one of each: new accounts get no copies, the owner's are shared.
        assertThat(samples).extracting(b -> b.get("title").asText()).containsExactlyInAnyOrder(
                "Plansza przykładowa", "Plansza przykładowa: Rozmaitości", "Plansza przykładowa: Świat i popkultura");
        assertThat(samples).allSatisfy(b -> {
            assertThat(b.get("ownerName").asText()).isEqualTo(HostClient.SAMPLE_OWNER);
            assertThat(b.get("mine").asBoolean()).isFalse();
            assertThat(b.get("questions").asInt()).isEqualTo(50);
            assertThat(b.get("hasFinal").asBoolean()).isTrue();
        });
        assertThat(samples(HostClient.sampleOwner(rest).get("/api/boards").getBody()))
                .allSatisfy(b -> assertThat(b.get("mine").asBoolean()).isTrue());
    }

    /** The sample owner's boards (other tests may import copies of a sample under their own account). */
    private static JsonNode samples(JsonNode boards) {
        ArrayNode result = JsonNodeFactory.instance.arrayNode();
        boards.forEach(b -> {
            if (HostClient.SAMPLE_OWNER.equals(b.path("ownerName").asText())) {
                result.add(b);
            }
        });
        return result;
    }

    @Test
    void createReadUpdateDelete() {
        ResponseEntity<JsonNode> created = host.post("/api/boards", board("Quiz", "Wisła"));
        assertThat(created.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        String id = created.getBody().get("id").asText();
        long version = created.getBody().get("version").asLong();

        JsonNode loaded = host.get("/api/boards/" + id).getBody();
        assertThat(loaded.at("/board/rounds/0/categories/0/questions/0/answer").asText()).isEqualTo("Wisła");
        assertThat(loaded.at("/board/rounds/0/categories/0/questions/0/alternatives/0").asText()).isEqualTo("Vistula");

        ResponseEntity<JsonNode> updated = put(id, version, board("Quiz 2", "Odra"));
        assertThat(updated.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(updated.getBody().get("version").asLong()).isGreaterThan(version);
        assertThat(updated.getBody().at("/board/title").asText()).isEqualTo("Quiz 2");
        assertThat(updated.getBody().at("/board/rounds/0/categories/0/questions/0/answer").asText()).isEqualTo("Odra");

        // Saving again with the old version (e.g. a second editor window) is rejected.
        ResponseEntity<JsonNode> stale = put(id, version, board("Quiz 3", "Bug"));
        assertThat(stale.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
        assertThat(stale.getBody().get("code").asText()).isEqualTo("CONFLICT");

        host.delete("/api/boards/" + id);
        assertThat(host.get("/api/boards/" + id).getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
    }

    @Test
    void anotherHostSeesAndPlaysTheBoardButCannotChangeIt() {
        JsonNode created = host.post("/api/boards", board("Moja", "Wisła")).getBody();
        String id = created.get("id").asText();
        long version = created.get("version").asLong();
        assertThat(created.get("mine").asBoolean()).isTrue();
        HostClient other = HostClient.registered(rest);

        assertThat(other.get("/api/boards").getBody()).anySatisfy(b -> {
            assertThat(b.get("id").asText()).isEqualTo(id);
            assertThat(b.get("mine").asBoolean()).isFalse();
            assertThat(b.get("ownerName").asText()).startsWith("host-");
        });
        ResponseEntity<JsonNode> read = other.get("/api/boards/" + id);
        assertThat(read.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(read.getBody().get("mine").asBoolean()).isFalse();
        assertThat(other.post("/api/rooms", Map.of("boardId", id)).getStatusCode()).isEqualTo(HttpStatus.CREATED);

        ObjectNode body = json.createObjectNode().put("version", version);
        body.set("board", board("Przejęta", "Odra"));
        ResponseEntity<JsonNode> update = other.put("/api/boards/" + id, body);
        assertThat(update.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
        assertThat(update.getBody().get("code").asText()).isEqualTo("NOT_OWNER");
        assertThat(other.delete("/api/boards/" + id).getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
        assertThat(host.get("/api/boards/" + id).getBody().at("/board/title").asText()).isEqualTo("Moja");
    }

    @Test
    void invalidBoardIsRejectedWithAllErrors() {
        ResponseEntity<JsonNode> response = host.post("/api/boards", board("", ""));

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(response.getBody().get("code").asText()).isEqualTo("VALIDATION_FAILED");
        assertThat(response.getBody().get("errors")).hasSize(2);
    }

    @Test
    void exportedBoardCanBeImportedAgain() {
        HostClient.sampleOwner(rest);
        String sampleId = samples(host.get("/api/boards").getBody()).get(0).get("id").asText();
        JsonNode exported = host.get("/api/boards/" + sampleId).getBody().get("board");

        ResponseEntity<JsonNode> imported = host.post("/api/boards", exported);

        assertThat(imported.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        assertThat(imported.getBody().get("board")).isEqualTo(exported);
    }

    @Test
    void roomIsCreatedFromAChosenBoard() {
        String id = host.post("/api/boards", board("Do gry", "Wisła")).getBody().get("id").asText();

        ResponseEntity<JsonNode> room = host.post("/api/rooms", Map.of("boardId", id));
        ResponseEntity<JsonNode> missing = host.post("/api/rooms",
                Map.of("boardId", "00000000-0000-0000-0000-000000000000"));

        assertThat(room.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        assertThat(room.getBody().get("roomId").asText()).hasSize(6);
        assertThat(missing.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
    }

    private ResponseEntity<JsonNode> put(String id, long version, ObjectNode board) {
        ObjectNode body = json.createObjectNode().put("version", version);
        body.set("board", board);
        return host.put("/api/boards/" + id, body);
    }

    /** One round, one category, one question. */
    private ObjectNode board(String title, String answer) {
        ObjectNode question = json.createObjectNode().put("value", 100).put("prompt", "Najdłuższa rzeka?")
                .put("answer", answer);
        question.putArray("alternatives").add("Vistula");
        ObjectNode category = json.createObjectNode().put("title", "Geografia");
        category.putArray("questions").add(question);
        ObjectNode round = json.createObjectNode().put("type", "SINGLE");
        round.putArray("categories").add(category);
        ObjectNode board = json.createObjectNode().put("title", title);
        board.putArray("rounds").add(round);
        return board;
    }
}
