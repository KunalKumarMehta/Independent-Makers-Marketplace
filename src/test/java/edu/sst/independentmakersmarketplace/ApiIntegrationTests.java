package edu.sst.independentmakersmarketplace;

import com.jayway.jsonpath.JsonPath;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;

import static org.hamcrest.Matchers.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** Runs against the configured PostgreSQL database. Every test is rolled back. */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class ApiIntegrationTests {

    private static final int UNKNOWN_ID = -1;

    @Autowired MockMvc mvc;
    @Autowired EntityManager em;

    // Makes emails and tags unique, so rows already in the database do not affect the tests
    private final String run = Long.toString(System.nanoTime());
    private final String email = "clay" + run + "@example.test";
    private final String ceramics = "ceramics" + run;
    private final String drinkware = "drinkware" + run;
    private int profileId;
    private int listingId;

    @BeforeEach
    void createSample() throws Exception {
        profileId = id(send(post("/api/profiles"), """
                {"shopName":"Clay Studio","email":"%s","description":"Makes ceramic kitchenware","tags":["%s"]}
                """.formatted(email, ceramics)).andExpect(status().isCreated()));
        listingId = id(send(post("/api/listings"), """
                {"name":"Glazed tea mug","description":"Handmade blue stoneware mug","tags":["%s"],"ownerId":%d}
                """.formatted(drinkware, profileId)).andExpect(status().isCreated()));
    }

    @Test
    void readsReturnTheDtoFields() throws Exception {
        read("/api/profiles/" + profileId)
                .andExpect(jsonPath("$.*", hasSize(5)))
                .andExpect(jsonPath("$.id").value(profileId))
                .andExpect(jsonPath("$.shopName").value("Clay Studio"))
                .andExpect(jsonPath("$.email").value(email))
                .andExpect(jsonPath("$.description").value("Makes ceramic kitchenware"))
                .andExpect(jsonPath("$.tags", contains(ceramics)));
        read("/api/listings/" + listingId)
                .andExpect(jsonPath("$.*", hasSize(5)))
                .andExpect(jsonPath("$.id").value(listingId))
                .andExpect(jsonPath("$.name").value("Glazed tea mug"))
                .andExpect(jsonPath("$.description").value("Handmade blue stoneware mug"))
                .andExpect(jsonPath("$.tags", contains(drinkware)))
                .andExpect(jsonPath("$.ownerId").value(profileId));
        read("/api/profiles").andExpect(jsonPath("$[*].id", hasItem(profileId)));
        read("/api/listings").andExpect(jsonPath("$[*].id", hasItem(listingId)));
    }

    @Test
    void searchMatchesWholeTagInAnyCaseAndReturnsEachRecordOnce() throws Exception {
        // Two tags that both match the search must not return the record twice
        send(patch("/api/profiles/" + profileId), "{\"tags\":[\"%s\",\"%s\",\" other \"]}"
                .formatted(ceramics, ceramics.toUpperCase())).andExpect(status().isOk());
        send(patch("/api/listings/" + listingId), "{\"tags\":[\"%s\",\"%s\",\" other \"]}"
                .formatted(drinkware, drinkware.toUpperCase())).andExpect(status().isOk());

        read("/api/profiles/search?tag=C" + ceramics.substring(1))
                .andExpect(jsonPath("$[*].id", contains(profileId)))
                .andExpect(jsonPath("$[0].tags", hasSize(3)))
                .andExpect(jsonPath("$[0].tags", hasItem("other")));
        read("/api/listings/search?tag=D" + drinkware.substring(1))
                .andExpect(jsonPath("$[*].id", contains(listingId)))
                .andExpect(jsonPath("$[0].tags", hasSize(3)))
                .andExpect(jsonPath("$[0].tags", hasItem("other")));

        String partOfTag = run.substring(1);
        read("/api/profiles/search?tag=" + partOfTag).andExpect(content().json("[]"));
        read("/api/listings/search?tag=" + partOfTag).andExpect(content().json("[]"));
    }

    @Test
    void listingsAreFoundThroughTheirOwner() throws Exception {
        int emptyShop = createProfile("empty" + run + "@example.test");

        read("/api/listings/by-owner/" + profileId).andExpect(jsonPath("$[*].id", contains(listingId)));
        read("/api/listings/by-owner/" + emptyShop).andExpect(content().json("[]"));
        mvc.perform(get("/api/listings/by-owner/" + UNKNOWN_ID)).andExpect(status().isNotFound());
    }

    @Test
    void putReplacesEveryEditableFieldButNotIdOrOwner() throws Exception {
        int otherShop = createProfile("other" + run + "@example.test");

        send(put("/api/profiles/" + profileId), """
                {"id":999,"shopName":"New","email":"NEW%s@example.test","description":"New text","tags":[]}
                """.formatted(run)).andExpect(status().isOk());
        send(put("/api/listings/" + listingId), """
                {"id":999,"name":"New","description":"New text","tags":["b","a"],"ownerId":%d}
                """.formatted(otherShop)).andExpect(status().isOk());

        read("/api/profiles/" + profileId)
                .andExpect(jsonPath("$.shopName").value("New"))
                .andExpect(jsonPath("$.email").value("new" + run + "@example.test"))
                .andExpect(jsonPath("$.description").value("New text"))
                .andExpect(jsonPath("$.tags", empty()));
        read("/api/listings/" + listingId)
                .andExpect(jsonPath("$.name").value("New"))
                .andExpect(jsonPath("$.description").value("New text"))
                .andExpect(jsonPath("$.tags", contains("a", "b")))
                .andExpect(jsonPath("$.ownerId").value(profileId));
    }

    @Test
    void patchChangesOnlySentFieldsAndTreatsNullAsOmitted() throws Exception {
        send(patch("/api/profiles/" + profileId), "{\"shopName\":\"New\",\"email\":null,\"tags\":null}")
                .andExpect(status().isOk());
        send(patch("/api/listings/" + listingId), "{\"description\":\"New text\",\"name\":null}")
                .andExpect(status().isOk());

        read("/api/profiles/" + profileId)
                .andExpect(jsonPath("$.shopName").value("New"))
                .andExpect(jsonPath("$.email").value(email))
                .andExpect(jsonPath("$.description").value("Makes ceramic kitchenware"))
                .andExpect(jsonPath("$.tags", contains(ceramics)));
        read("/api/listings/" + listingId)
                .andExpect(jsonPath("$.name").value("Glazed tea mug"))
                .andExpect(jsonPath("$.description").value("New text"))
                .andExpect(jsonPath("$.tags", contains(drinkware)))
                .andExpect(jsonPath("$.ownerId").value(profileId));
    }

    @Test
    void emailOfAnotherProfileIsRejectedInAnyCase() throws Exception {
        String body = "{\"shopName\":\"s\",\"email\":\"%s\",\"description\":\"d\",\"tags\":[]}";
        String other = "/api/profiles/" + createProfile("other" + run + "@example.test");

        send(post("/api/profiles"), body.formatted(email.toUpperCase())).andExpect(status().isConflict());
        send(put(other), body.formatted(email.toUpperCase())).andExpect(status().isConflict());
        send(patch(other), "{\"email\":\"" + email.toUpperCase() + "\"}").andExpect(status().isConflict());
        // A profile may keep its own email
        send(patch("/api/profiles/" + profileId), "{\"email\":\"" + email.toUpperCase() + "\"}")
                .andExpect(status().isOk());
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', quoteCharacter = '`', textBlock = """
            POST  | /api/profiles    | {"shopName":" ","email":"a@example.test","description":"d"}
            POST  | /api/profiles    | {"shopName":"s","email":"not-an-email","description":"d"}
            POST  | /api/profiles    | {"shopName":"s","email":"a@example.test","description":"d","tags":[" "]}
            POST  | /api/profiles    | {"shopName":
            PUT   | /api/profiles/%d | {"shopName":"s","email":"a@example.test","description":"d"}
            PATCH | /api/profiles/%d | {"shopName":" "}
            PATCH | /api/profiles/%d | {"shopName":"\\u0001"}
            PATCH | /api/profiles/%d | {"email":""}
            POST  | /api/profiles    | {"shopName":"a\\u0000b","email":"a@example.test","description":"d"}
            PATCH | /api/profiles/%d | {"tags":["a\\u0000b"]}
            PATCH | /api/listings/%d | {"description":"a\\u0000b"}
            PUT   | /api/listings/%d | {"name":"n","description":"d"}
            POST  | /api/listings    | {"name":"n","description":"d"}
            POST  | /api/listings    | {"name":"n","description":"d","ownerId":1.9}
            PUT   | /api/listings/%d | {"name":"n","tags":[]}
            PATCH | /api/listings/%d | {"tags":[null]}
            """)
    void invalidBodiesAreRejected(String method, String url, String body) throws Exception {
        int id = url.contains("profiles") ? profileId : listingId;
        send(request(org.springframework.http.HttpMethod.valueOf(method), url.formatted(id)), body)
                .andExpect(status().isBadRequest());
    }

    @Test
    void tooLongValuesAreRejected() throws Exception {
        String profile = "/api/profiles/" + profileId;
        String listing = "/api/listings/" + listingId;
        for (String[] c : new String[][]{{profile, "shopName"}, {listing, "name"}}) {
            send(patch(c[0]), "{\"%s\":\"%s\"}".formatted(c[1], "x".repeat(255))).andExpect(status().isOk());
            send(patch(c[0]), "{\"%s\":\"%s\"}".formatted(c[1], "x".repeat(256))).andExpect(status().isBadRequest());
            send(patch(c[0]), "{\"description\":\"%s\"}".formatted("x".repeat(2001))).andExpect(status().isBadRequest());
            send(patch(c[0]), "{\"tags\":[\"%s\"]}".formatted("x".repeat(51))).andExpect(status().isBadRequest());
        }
        // POST and PUT have their own DTOs
        String profileBody = "{\"shopName\":\"s\",\"email\":\"a@example.test\",\"description\":\"%s\",\"tags\":[]}"
                .formatted("x".repeat(2001));
        String listingBody = "{\"name\":\"n\",\"description\":\"%s\",\"tags\":[],\"ownerId\":%d}"
                .formatted("x".repeat(2001), profileId);
        send(post("/api/profiles"), profileBody).andExpect(status().isBadRequest());
        send(put(profile), profileBody).andExpect(status().isBadRequest());
        send(post("/api/listings"), listingBody).andExpect(status().isBadRequest());
        send(put(listing), listingBody).andExpect(status().isBadRequest());
    }

    @Test
    void emptyTagsArrayRemovesTheTagsOfAListing() throws Exception {
        send(patch("/api/listings/" + listingId), "{\"tags\":[]}").andExpect(status().isOk());

        read("/api/listings/" + listingId).andExpect(jsonPath("$.tags", empty()));
    }

    @Test
    void listsStayInIdOrderAfterAnUpdate() throws Exception {
        int second = id(send(post("/api/listings"),
                "{\"name\":\"n\",\"description\":\"d\",\"tags\":[\"%s\"],\"ownerId\":%d}"
                        .formatted(drinkware, profileId)).andExpect(status().isCreated()));
        send(patch("/api/listings/" + listingId), "{\"name\":\"New\"}").andExpect(status().isOk());

        read("/api/listings/by-owner/" + profileId).andExpect(jsonPath("$[*].id", contains(listingId, second)));
        read("/api/listings/search?tag=" + drinkware).andExpect(jsonPath("$[*].id", contains(listingId, second)));
        read("/api/listings").andExpect(jsonPath("$[-2:].id", contains(listingId, second)));
    }

    @Test
    void emailsThatDifferOnlyInDotlessIAreDifferent() throws Exception {
        createProfile("i" + run + "@example.test");
        createProfile("\u0131" + run + "@example.test");
    }

    @Test
    void invalidParametersAreRejected() throws Exception {
        for (String url : new String[]{"/api/profiles", "/api/listings"}) {
            mvc.perform(get(url + "/abc")).andExpect(status().isBadRequest());
            mvc.perform(get(url + "/search")).andExpect(status().isBadRequest());
            mvc.perform(get(url + "/search?tag= ")).andExpect(status().isBadRequest());
            mvc.perform(get(url + "/search").param("tag", "a\0b")).andExpect(status().isBadRequest());
        }
    }

    @Test
    void missingRecordsAndOwnersAreNotFound() throws Exception {
        String profile = "/api/profiles/" + UNKNOWN_ID;
        String listing = "/api/listings/" + UNKNOWN_ID;
        mvc.perform(get(profile)).andExpect(status().isNotFound());
        mvc.perform(get(listing)).andExpect(status().isNotFound());
        send(patch(profile), "{}").andExpect(status().isNotFound());
        send(patch(listing), "{}").andExpect(status().isNotFound());
        send(put(profile), "{\"shopName\":\"s\",\"email\":\"a@example.test\",\"description\":\"d\",\"tags\":[]}")
                .andExpect(status().isNotFound());
        send(put(listing), "{\"name\":\"n\",\"description\":\"d\",\"tags\":[]}").andExpect(status().isNotFound());
        send(post("/api/listings"), "{\"name\":\"n\",\"description\":\"d\",\"ownerId\":" + UNKNOWN_ID + "}")
                .andExpect(status().isNotFound());
    }

    private int createProfile(String email) throws Exception {
        return id(send(post("/api/profiles"),
                "{\"shopName\":\"s\",\"email\":\"" + email + "\",\"description\":\"d\"}")
                .andExpect(status().isCreated()));
    }

    private ResultActions send(MockHttpServletRequestBuilder request, String json) throws Exception {
        return mvc.perform(request.contentType(MediaType.APPLICATION_JSON).content(json));
    }

    /** Reads from the database, not from entities that an earlier request left in the test transaction. */
    private ResultActions read(String url) throws Exception {
        em.flush();
        em.clear();
        return mvc.perform(get(url)).andExpect(status().isOk());
    }

    private static int id(ResultActions created) throws Exception {
        return JsonPath.read(created.andReturn().getResponse().getContentAsString(), "$.id");
    }
}
