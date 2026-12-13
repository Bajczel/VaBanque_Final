package com.vabanque.library;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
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

import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
class CategoryLibraryApiIntegrationTest {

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
    void everyoneFindsTheSampleCategoriesOfTheirOwner() {
        HostClient.sampleOwner(rest);

        JsonNode found = host.get("/api/categories?q=Z planszy").getBody();

        // 10 categories from each of the 3 sample boards (finals are not included), one of each.
        assertThat(found).hasSize(30);
        assertThat(found).allSatisfy(c -> {
            assertThat(c.at("/category/questions").size()).isEqualTo(5);
            assertThat(c.get("ownerName").asText()).isEqualTo(HostClient.SAMPLE_OWNER);
            assertThat(c.get("mine").asBoolean()).isFalse();
        });
        assertThat(found).extracting(c -> c.at("/category/title").asText()).doesNotHaveDuplicates();
    }

    @Test
    void createSearchUpdateDelete() {
        ResponseEntity<JsonNode> created = host.post("/api/categories",
                category("Rzeki Polski", "  Wisła  ", "geografia, łatwe"));
        assertThat(created.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        String id = created.getBody().get("id").asText();
        long version = created.getBody().get("version").asLong();
        assertThat(created.getBody().at("/category/questions/0/answer").asText()).isEqualTo("Wisła");

        // Case-insensitive, by title or description.
        assertThat(ids(host.get("/api/categories?q=RZEKI"))).contains(id);
        assertThat(ids(host.get("/api/categories?q=geografia"))).contains(id);
        assertThat(ids(host.get("/api/categories?q=nic-takiego"))).doesNotContain(id);
        // LIKE wildcards are literal characters.
        assertThat(ids(host.get("/api/categories?q=%"))).doesNotContain(id);

        ResponseEntity<JsonNode> updated = put(id, version, category("Rzeki", "Odra", null));
        assertThat(updated.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(updated.getBody().at("/category/title").asText()).isEqualTo("Rzeki");
        assertThat(put(id, version, category("Rzeki", "Bug", null)).getStatusCode()).isEqualTo(HttpStatus.CONFLICT);

        host.delete("/api/categories/" + id);
        assertThat(host.get("/api/categories/" + id).getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
    }

    @Test
    void anotherHostFindsTheCategoryButCannotChangeIt() {
        JsonNode created = host.post("/api/categories", category("Wspólna", "Wisła", null)).getBody();
        String id = created.get("id").asText();
        HostClient other = HostClient.registered(rest);

        assertThat(ids(other.get("/api/categories?q=Wspólna"))).contains(id);
        ResponseEntity<JsonNode> read = other.get("/api/categories/" + id);
        assertThat(read.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(read.getBody().get("mine").asBoolean()).isFalse();

        ObjectNode body = json.createObjectNode().put("version", created.get("version").asLong());
        body.set("category", category("Przejęta", "Odra", null));
        ResponseEntity<JsonNode> update = other.put("/api/categories/" + id, body);
        assertThat(update.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
        assertThat(update.getBody().get("code").asText()).isEqualTo("NOT_OWNER");
        assertThat(other.delete("/api/categories/" + id).getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
        assertThat(host.get("/api/categories/" + id).getBody().at("/category/title").asText()).isEqualTo("Wspólna");
    }

    @Test
    void invalidCategoryIsRejectedWithAllErrors() {
        ResponseEntity<JsonNode> response = host.post("/api/categories", category("", "", null));

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(response.getBody().get("code").asText()).isEqualTo("VALIDATION_FAILED");
        assertThat(response.getBody().get("errors")).hasSize(2);
        assertThat(response.getBody().get("errors").get(1).asText()).startsWith("Pytanie 1:");
    }

    private ResponseEntity<JsonNode> put(String id, long version, ObjectNode category) {
        ObjectNode body = json.createObjectNode().put("version", version);
        body.set("category", category);
        return host.put("/api/categories/" + id, body);
    }

    private static List<String> ids(ResponseEntity<JsonNode> response) {
        List<String> ids = new ArrayList<>();
        response.getBody().forEach(c -> ids.add(c.get("id").asText()));
        return ids;
    }

    private ObjectNode category(String title, String answer, String description) {
        ObjectNode question = json.createObjectNode().put("prompt", "Najdłuższa rzeka?").put("answer", answer);
        question.putArray("alternatives").add("Vistula");
        ObjectNode category = json.createObjectNode().put("title", title).put("description", description);
        category.putArray("questions").add(question);
        return category;
    }
}
