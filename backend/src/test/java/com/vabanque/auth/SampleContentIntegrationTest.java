package com.vabanque.auth;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.vabanque.support.HostClient;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.core.io.ClassPathResource;
import org.springframework.http.HttpStatus;
import org.springframework.test.context.ActiveProfiles;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Samples go to their owner's account; unchanged copies in other accounts (from the time every account
 * got its own copy) are removed, edited copies stay. Own database and owner, so the shared test
 * database with "Bajczel" is not affected.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "spring.datasource.url=jdbc:h2:mem:samples;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1",
        "vabanque.samples.owner=Wlasciciel"})
@ActiveProfiles("test")
class SampleContentIntegrationTest {

    @Autowired
    TestRestTemplate rest;

    @Autowired
    ObjectMapper json;

    @Autowired
    SampleContent samples;

    @Test
    void samplesGoToTheOwnerOnceAndUnchangedCopiesOfOthersAreRemoved() throws Exception {
        HostClient other = HostClient.account(rest, "Inny");
        assertThat(titles(other.get("/api/boards").getBody())).as("no own copies any more").isEmpty();
        // Copies from before: one unchanged, one edited.
        other.post("/api/boards", sample("boards/sample.json"));
        ObjectNode edited = sample("boards/sample-2.json");
        ((ObjectNode) edited.at("/rounds/0/categories/0/questions/0")).put("answer", "Zmieniona odpowiedź");
        other.post("/api/boards", edited);

        HostClient owner = HostClient.account(rest, "Wlasciciel");

        JsonNode boards = owner.get("/api/boards").getBody();
        List<String> ownerBoards = new ArrayList<>();
        List<String> otherBoards = new ArrayList<>();
        boards.forEach(b -> (b.get("mine").asBoolean() ? ownerBoards : otherBoards).add(b.get("title").asText()));
        assertThat(ownerBoards).containsExactlyInAnyOrder("Plansza przykładowa",
                "Plansza przykładowa: Rozmaitości", "Plansza przykładowa: Świat i popkultura");
        assertThat(otherBoards).containsExactly("Plansza przykładowa: Rozmaitości");
        assertThat(owner.get("/api/categories?q=Z planszy").getBody()).hasSize(30);

        // A sample the owner deleted does not come back at the next start.
        String id = null;
        for (JsonNode b : boards) {
            if (b.get("mine").asBoolean() && b.get("title").asText().equals("Plansza przykładowa: Rozmaitości")) {
                id = b.get("id").asText();
            }
        }
        assertThat(owner.delete("/api/boards/" + id).getStatusCode()).isEqualTo(HttpStatus.NO_CONTENT);
        samples.installAtStartup();
        assertThat(titles(owner.get("/api/boards").getBody())).hasSize(3); // 2 samples + the edited copy
    }

    private ObjectNode sample(String path) throws Exception {
        try (InputStream in = new ClassPathResource(path).getInputStream()) {
            return (ObjectNode) json.readTree(in);
        }
    }

    private static List<String> titles(JsonNode boards) {
        List<String> titles = new ArrayList<>();
        boards.forEach(b -> titles.add(b.get("title").asText()));
        return titles;
    }
}
