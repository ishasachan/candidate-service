package com.example.candidates;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.anonymous;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

/** Drives the HTTP API against a real PostgreSQL, so SQL, constraints and migrations are tested too. */
@SpringBootTest(properties = {"DB_PASSWORD=unused", "API_USERNAME=test-user", "API_PASSWORD=test-password"})
@AutoConfigureMockMvc
@Testcontainers
@WithMockUser
class CandidateApiTest {

    private static final String URL = "/api/v1/candidates";

    @Container
    @ServiceConnection
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:17-alpine");

    @Autowired
    MockMvc mvc;
    @Autowired
    JsonMapper json;
    @Autowired
    JdbcTemplate jdbc;

    @BeforeEach
    void emptyDatabase() {
        jdbc.execute("TRUNCATE candidates CASCADE");
    }

    // --- CRUD ---

    @Test
    void createsAndReadsBackANormalisedCandidate() throws Exception {
        ObjectNode body = candidate("  Priya Sharma ", "Priya@Example.com", "Pune, India", 5, "NEW", "Java", "java", "SQL");

        String created = send(post(URL), body)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.fullName").value("Priya Sharma"))
                .andExpect(jsonPath("$.email").value("priya@example.com"))
                .andExpect(jsonPath("$.skills", contains("java", "sql")))
                .andExpect(jsonPath("$.version").value(0))
                .andReturn().getResponse().getContentAsString();

        String id = json.readTree(created).get("id").asString();
        mvc.perform(get(URL + "/" + id)).andExpect(status().isOk()).andExpect(content().json(created));
    }

    @Test
    void locationHeaderPointsToTheNewCandidate() throws Exception {
        String location = send(post(URL), candidate("A", "a@example.com", null, 1, "NEW"))
                .andExpect(header().exists("Location"))
                .andReturn().getResponse().getHeader("Location");
        mvc.perform(get(location)).andExpect(status().isOk());
    }

    @Test
    void updateReplacesFieldsAndSkills() throws Exception {
        String id = create("Priya", "p@example.com", "Pune", 5, "NEW", "java", "sql");

        ObjectNode change = candidate("Priya S", "p@example.com", null, 6, "SCREENING", "java", "aws").put("version", 0);
        send(put(URL + "/" + id), change)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.version").value(1));

        mvc.perform(get(URL + "/" + id))
                .andExpect(jsonPath("$.fullName").value("Priya S"))
                .andExpect(jsonPath("$.location").isEmpty())
                .andExpect(jsonPath("$.status").value("SCREENING"))
                .andExpect(jsonPath("$.skills", contains("aws", "java")));
    }

    @Test
    void deleteRemovesTheCandidateAndItsSkills() throws Exception {
        String id = create("Priya", "p@example.com", "Pune", 5, "NEW", "java");

        mvc.perform(delete(URL + "/" + id)).andExpect(status().isNoContent());

        mvc.perform(get(URL + "/" + id)).andExpect(status().isNotFound());
        assertThat(jdbc.queryForObject("SELECT count(*) FROM candidate_skills", Long.class)).isZero();
    }

    @Test
    void unknownIdIsNotFoundForEveryOperation() throws Exception {
        String url = URL + "/" + UUID.randomUUID();
        mvc.perform(get(url)).andExpect(status().isNotFound());
        mvc.perform(delete(url)).andExpect(status().isNotFound());
        send(put(url), candidate("A", "a@example.com", null, 1, "NEW").put("version", 0)).andExpect(status().isNotFound());
    }

    // --- Conflicts ---

    @Test
    void emailIsUniqueIgnoringCase() throws Exception {
        create("A", "same@example.com", null, 1, "NEW");
        String other = create("B", "other@example.com", null, 1, "NEW");

        send(post(URL), candidate("C", "SAME@example.com", null, 1, "NEW")).andExpect(status().isConflict());
        send(put(URL + "/" + other), candidate("B", "same@example.com", null, 1, "NEW").put("version", 0))
                .andExpect(status().isConflict());
    }

    @Test
    void staleUpdateIsRejectedAndChangesNothing() throws Exception {
        String id = create("Original", "a@example.com", null, 1, "NEW");
        send(put(URL + "/" + id), candidate("First", "a@example.com", null, 1, "NEW").put("version", 0))
                .andExpect(status().isOk());

        send(put(URL + "/" + id), candidate("Second", "a@example.com", null, 1, "NEW").put("version", 0))
                .andExpect(status().isConflict());

        mvc.perform(get(URL + "/" + id)).andExpect(jsonPath("$.fullName").value("First"));
    }

    @Test
    void onlyOneOfManySimultaneousUpdatesWins() throws Exception {
        String id = create("Original", "a@example.com", null, 1, "NEW");
        List<Callable<Integer>> updates = new ArrayList<>();
        for (int i = 0; i < 8; i++) {
            ObjectNode body = candidate("Writer " + i, "a@example.com", null, 1, "NEW").put("version", 0);
            updates.add(() -> mvc.perform(put(URL + "/" + id)
                            .with(user("u")) // @WithMockUser does not reach other threads
                            .contentType(MediaType.APPLICATION_JSON).content(body.toString()))
                    .andReturn().getResponse().getStatus());
        }
        List<Integer> statuses = new ArrayList<>();
        try (var pool = Executors.newFixedThreadPool(8)) {
            for (Future<Integer> result : pool.invokeAll(updates)) {
                statuses.add(result.get());
            }
        }
        assertThat(statuses).containsOnly(200, 409).containsOnlyOnce(200);
    }

    // --- Invalid input ---

    @Test
    void reportsEveryInvalidField() throws Exception {
        ObjectNode body = candidate(" ", "not-an-email", null, -1, "NEW", "a,b").put("phone", "call me");
        send(post(URL), body)
                .andExpect(status().isBadRequest())
                .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.errors.fullName").exists())
                .andExpect(jsonPath("$.errors.email").exists())
                .andExpect(jsonPath("$.errors.phone").exists())
                .andExpect(jsonPath("$.errors.yearsOfExperience").exists())
                .andExpect(content().string(containsString("must not contain a comma")));
    }

    @Test
    void rejectsBodiesThatCannotBeRead() throws Exception {
        for (String body : List.of("{not json", "", "{\"status\":\"NOPE\"}")) {
            mvc.perform(post(URL).contentType(MediaType.APPLICATION_JSON).content(body))
                    .andExpect(status().isBadRequest())
                    .andExpect(content().string(not(containsString("com.example"))));
        }
        ObjectNode fractional = candidate("A", "a@example.com", null, 1, "NEW").put("yearsOfExperience", 3.7);
        send(post(URL), fractional).andExpect(status().isBadRequest());
    }

    @Test
    void rejectsNulCharactersPostgresCannotStore() throws Exception {
        send(post(URL), candidate("A\0B", "a@example.com", null, 1, "NEW")).andExpect(status().isBadRequest());
    }

    @Test
    void updateRequiresAVersion() throws Exception {
        String id = create("A", "a@example.com", null, 1, "NEW");
        send(put(URL + "/" + id), candidate("A", "a@example.com", null, 1, "NEW")).andExpect(status().isBadRequest());
    }

    @ParameterizedTest
    @CsvSource({
            "/not-a-uuid",
            "?status=NOPE",
            "?minExperience=abc",
            "?minExperience=-1",
            "?minExperience=9&maxExperience=2",
            "?sort=email",
            "?sort=skills",
            "?page=2147483647&size=100",
    })
    void rejectsBadUrls(String suffix) throws Exception {
        mvc.perform(get(URL + suffix))
                .andExpect(status().isBadRequest())
                .andExpect(content().string(not(containsString("com.example"))));
    }

    // --- Search and filters ---

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "q=SHARMA                                     | priya",
            "q=ravi@                                      | ravi",
            "q=engineer                                   | priya,ravi",
            "q=nobody                                     | ''",
            "location=india                               | priya,ravi",
            "status=NEW                                   | priya,meera",
            "status=NEW&status=HIRED                      | priya,ravi,meera",
            "skill=Java                                   | priya,ravi",
            "skill=java&skill=aws                         | ravi",
            "skill=java,aws                               | ravi",
            "minExperience=5                              | priya,ravi",
            "minExperience=2&maxExperience=5              | priya,meera",
            "q=engineer&skill=java&location=pune&status=NEW | priya",
            "q=engineer&status=REJECTED                   | ''",
            "q=                                           | priya,ravi,meera",
    })
    void filtersCombineWithAnd(String query, String expected) throws Exception {
        create("Priya Sharma", "priya@example.com", "Pune, India", "Backend Engineer", 5, "NEW", "java", "sql");
        create("Ravi Kumar", "ravi@example.com", "Mumbai, India", "Senior Engineer", 9, "HIRED", "java", "aws");
        create("Meera Rao", "meera@example.com", "London, UK", "Designer", 2, "NEW", "figma");

        String[] emails = expected.isEmpty() ? new String[0]
                : List.of(expected.split(",")).stream().map(n -> n + "@example.com").toArray(String[]::new);
        mvc.perform(get(URL + "?" + query))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[*].email", containsInAnyOrder(emails)))
                .andExpect(jsonPath("$.page.totalElements").value(emails.length));
    }

    @Test
    void searchTreatsWildcardsAsPlainText() throws Exception {
        create("Plain Name", "a@example.com", null, 1, "NEW");
        create("100% Match_er\\", "b@example.com", null, 1, "NEW");

        for (String term : List.of("%", "_", "\\")) {
            mvc.perform(get(URL).param("q", term)).andExpect(jsonPath("$.page.totalElements").value(1));
        }
    }

    @Test
    void pagesAreStableWhenSortValuesTie() throws Exception {
        for (int i = 0; i < 7; i++) {
            create("Same Name", "c" + i + "@example.com", null, 3, "NEW");
        }
        List<String> seen = new ArrayList<>();
        for (int page = 0; page < 3; page++) {
            String body = mvc.perform(get(URL + "?sort=fullName&size=3&page=" + page))
                    .andExpect(jsonPath("$.page.totalPages").value(3))
                    .andReturn().getResponse().getContentAsString();
            json.readTree(body).get("content").forEach(c -> seen.add(c.get("id").asString()));
        }
        assertThat(seen).hasSize(7).doesNotHaveDuplicates();
    }

    @Test
    void newestFirstByDefaultAndPageSizeIsCapped() throws Exception {
        create("Older", "a@example.com", null, 1, "NEW");
        create("Newer", "b@example.com", null, 1, "NEW");
        mvc.perform(get(URL + "?size=100000"))
                .andExpect(jsonPath("$.content[*].fullName", contains("Newer", "Older")))
                .andExpect(jsonPath("$.page.size").value(100));
    }

    // --- Security ---

    @Test
    void candidateDataAndApiDocsRequireLogin() throws Exception {
        mvc.perform(get(URL).with(anonymous())).andExpect(status().isUnauthorized());
        mvc.perform(get("/v3/api-docs").with(anonymous())).andExpect(status().isUnauthorized());
        mvc.perform(get("/actuator/health").with(anonymous())).andExpect(status().isOk());
    }

    // --- Helpers ---

    private ObjectNode candidate(String name, String email, String location, int years, String status, String... skills) {
        ObjectNode body = json.createObjectNode()
                .put("fullName", name).put("email", email).put("location", location)
                .put("yearsOfExperience", years).put("status", status);
        body.set("skills", json.valueToTree(skills));
        return body;
    }

    private String create(String name, String email, String location, int years, String status, String... skills)
            throws Exception {
        return create(name, email, location, null, years, status, skills);
    }

    private String create(String name, String email, String location, String title, int years, String status,
            String... skills) throws Exception {
        String response = send(post(URL), candidate(name, email, location, years, status, skills).put("currentTitle", title))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return json.readTree(response).get("id").asString();
    }

    private ResultActions send(MockHttpServletRequestBuilder request, ObjectNode body) throws Exception {
        return mvc.perform(request.contentType(MediaType.APPLICATION_JSON).content(body.toString()));
    }
}
