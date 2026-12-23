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
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.json.JsonCompareMode;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * Runs against the configured PostgreSQL database. Every test is rolled back.
 * Repeatable read, so rows that a running app adds meanwhile do not change the totals.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional(isolation = Isolation.REPEATABLE_READ)
class ApiIntegrationTests {

    private static final long UNKNOWN_ID = Long.MAX_VALUE;
    // Normal spaces, and Unicode spaces that String.trim() keeps
    private static final String PADDED_PROFILE = """
            {"shopName":" \\u2003%s\\u00a0 ","email":"%s","description":" \\u2003Some text\\u00a0 ","tags":[" \\u2003%s\\u00a0 "]}
            """;
    private static final String PADDED_LISTING = """
            {"name":" \\u2003%s\\u00a0 ","description":" \\u2003Some text\\u00a0 ","tags":[" \\u2003%s\\u00a0 "],"ownerId":%d}
            """;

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
        readLastPage("/api/profiles").andExpect(jsonPath("$.content[*].id", hasItem(profileId)));
        readLastPage("/api/listings").andExpect(jsonPath("$.content[*].id", hasItem(listingId)));
    }

    @Test
    void searchMatchesWholeTagInAnyCaseAndReturnsEachRecordOnce() throws Exception {
        // Two tags that both match the search must not return the record twice
        send(patch("/api/profiles/" + profileId), "{\"tags\":[\"%s\",\"%s\",\" other \"]}"
                .formatted(ceramics, ceramics.toUpperCase())).andExpect(status().isOk());
        send(patch("/api/listings/" + listingId), "{\"tags\":[\"%s\",\"%s\",\" other \"]}"
                .formatted(drinkware, drinkware.toUpperCase())).andExpect(status().isOk());

        read("/api/profiles/search?tag=C" + ceramics.substring(1))
                .andExpect(jsonPath("$.content[*].id", contains(profileId)))
                .andExpect(jsonPath("$.content[0].tags", hasSize(3)))
                .andExpect(jsonPath("$.content[0].tags", hasItem("other")));
        read("/api/listings/search?tag=D" + drinkware.substring(1))
                .andExpect(jsonPath("$.content[*].id", contains(listingId)))
                .andExpect(jsonPath("$.content[0].tags", hasSize(3)))
                .andExpect(jsonPath("$.content[0].tags", hasItem("other")));

        String partOfTag = run.substring(1);
        read("/api/profiles/search?tag=" + partOfTag).andExpect(jsonPath("$.content", empty()));
        read("/api/listings/search?tag=" + partOfTag).andExpect(jsonPath("$.content", empty()));
    }

    @Test
    void listingsAreFoundThroughTheirOwner() throws Exception {
        int emptyShop = createProfile("empty" + run + "@example.test");

        read("/api/listings/by-owner/" + profileId).andExpect(jsonPath("$.content[*].id", contains(listingId)));
        read("/api/listings/by-owner/" + emptyShop).andExpect(jsonPath("$.content", empty()));
        mvc.perform(get("/api/listings/by-owner/" + UNKNOWN_ID)).andExpect(status().isNotFound());
    }

    @Test
    void putReplacesEveryFieldButTheId() throws Exception {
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
                .andExpect(jsonPath("$.ownerId").value(otherShop));
    }

    @Test
    void patchChangesOnlySentFields() throws Exception {
        send(patch("/api/profiles/" + profileId), "{\"shopName\":\" New \"}")
                .andExpect(status().isOk());
        send(patch("/api/listings/" + listingId), "{\"description\":\"New text\"}")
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
        String body = "{\"shopName\":\"Shop\",\"email\":\"%s\",\"description\":\"Text.\",\"tags\":[]}";
        String other = "/api/profiles/" + createProfile("other" + run + "@example.test");

        send(post("/api/profiles"), body.formatted(email.toUpperCase())).andExpect(status().isConflict());
        send(put(other), body.formatted(email.toUpperCase())).andExpect(status().isConflict());
        send(patch(other), "{\"email\":\"" + email.toUpperCase() + "\"}").andExpect(status().isConflict());
        // A profile may keep its own email
        send(patch("/api/profiles/" + profileId), "{\"email\":\"" + email.toUpperCase() + "\"}")
                .andExpect(status().isOk());
    }

    /** The last column is the field that the error names, or - for an error without a field. */
    @ParameterizedTest
    @CsvSource(delimiter = '|', quoteCharacter = '`', textBlock = """
            POST  | /api/profiles    | {"shopName":" ","email":"a@example.test","description":"Text.","tags":[]}  | shopName
            POST  | /api/profiles    | {"shopName":" a ","email":"a@example.test","description":"Text.","tags":[]} | shopName
            POST  | /api/profiles    | {"shopName":"Shop","email":"not-an-email","description":"Text.","tags":[]} | email
            POST  | /api/profiles    | {"shopName":"Shop","description":"Text.","tags":[]}                        | email
            POST  | /api/profiles    | {"shopName":"Shop","email":"a@example.test","description":" Text ","tags":[]} | description
            POST  | /api/profiles    | {"shopName":"Shop","email":"a@example.test","description":"Text."}         | tags
            POST  | /api/profiles    | {"shopName":"Shop","email":"a@example.test","description":"Text.","tags":["ok"," "]} | tags[1]
            POST  | /api/profiles    | {"shopName":"a\\u0000b","email":"a@example.test","description":"Text.","tags":[]} | shopName
            POST  | /api/profiles    | {"shopName":                                                               | -
            POST  | /api/profiles    | []                                                                         | -
            POST  | /api/profiles    | null                                                                       | -
            PUT   | /api/profiles/%d | {"shopName":"Shop","email":"a@example.test","description":"Text."}         | tags
            PUT   | /api/profiles/%d | {"shopName":"Shop","email":"a@example.test","description":"Text.","tags":[null]} | tags[0]
            PUT   | /api/profiles/%d | {"email":"a@example.test","description":"Text.","tags":[]}                 | shopName
            PATCH | /api/profiles/%d | {"shopName":" "}                                                           | shopName
            PATCH | /api/profiles/%d | {"shopName":"\\u0001\\u0001"}                                              | shopName
            PATCH | /api/profiles/%d | {"email":""}                                                               | email
            PATCH | /api/profiles/%d | {"shopName":null}                                                          | shopName
            PATCH | /api/profiles/%d | {"email":null}                                                             | email
            PATCH | /api/profiles/%d | {"description":null}                                                       | description
            PATCH | /api/profiles/%d | {"tags":null}                                                              | tags
            PATCH | /api/profiles/%d | {"tags":["a\\u0000b"]}                                                     | tags[0]
            PATCH | /api/profiles/%d | {"tags":["ok","a\\ud800"]}                                                | tags[1]
            PATCH | /api/profiles/%d | {"email":"a\\ud800@example.test"}                                         | email
            POST  | /api/listings    | {"name":"Mug","ownerId":99999999999999999999}                              | ownerId
            PATCH | /api/profiles/%d | {"tags":"ceramics"}                                                        | tags
            POST  | /api/listings    | {"name":"Mug","description":"Text.","tags":[]}                             | ownerId
            POST  | /api/listings    | {"name":"Mug","description":"Text.","tags":[],"ownerId":0}                 | ownerId
            POST  | /api/listings    | {"name":"Mug","description":"Text.","tags":[],"ownerId":1.9}               | ownerId
            POST  | /api/listings    | {"name":"Mug","description":"Text.","tags":[],"ownerId":"abc"}             | ownerId
            POST  | /api/listings    | {"name":"Mug","description":"Text.","ownerId":1}                           | tags
            PUT   | /api/listings/%d | {"name":"Mug","description":"Text.","tags":[]}                             | ownerId
            PUT   | /api/listings/%d | {"name":"Mug","tags":[],"ownerId":1}                                       | description
            PATCH | /api/listings/%d | {"name":null}                                                              | name
            PATCH | /api/listings/%d | {"description":null}                                                       | description
            PATCH | /api/listings/%d | {"tags":null}                                                              | tags
            PATCH | /api/listings/%d | {"ownerId":null}                                                           | ownerId
            PATCH | /api/listings/%d | {"ownerId":-1}                                                             | ownerId
            PATCH | /api/listings/%d | {"description":"a\\u0000bcdef"}                                            | description
            PATCH | /api/listings/%d | {"name":"New name","tags":[null]}                                          | tags[0]
            PATCH | /api/listings/%d |                                                                            | -
            """)
    void invalidBodiesAreRejectedAndChangeNothing(String method, String url, String body, String field)
            throws Exception {
        boolean profile = url.contains("profiles");
        String path = url.formatted(profile ? profileId : listingId);
        String record = profile ? "/api/profiles/" + profileId : "/api/listings/" + listingId;
        String before = body(read(record));
        long total = total(read(url.replace("/%d", "")));

        isError(send(request(HttpMethod.valueOf(method), path), body == null ? "" : body), 400, path)
                .andExpect(field.equals("-")
                        ? jsonPath("$.errors", anEmptyMap())
                        : jsonPath("$.errors", allOf(aMapWithSize(1), hasKey(field))));

        read(record).andExpect(content().json(before, JsonCompareMode.STRICT));
        read(url.replace("/%d", "")).andExpect(jsonPath("$.totalElements").value(total));
    }

    @Test
    void lengthsAreCheckedAfterTrimming() throws Exception {
        String profile = "/api/profiles/" + profileId;
        String listing = "/api/listings/" + listingId;
        for (String[] c : new String[][]{{profile, "shopName"}, {listing, "name"}}) {
            for (String[] limit : new String[][]{{c[1], "2", "100"}, {"description", "5", "1000"}}) {
                int min = Integer.parseInt(limit[1]);
                int max = Integer.parseInt(limit[2]);
                String json = "{\"" + limit[0] + "\":\"   %s   \"}";
                send(patch(c[0]), json.formatted("x".repeat(min))).andExpect(status().isOk())
                        .andExpect(jsonPath("$." + limit[0]).value("x".repeat(min)));
                send(patch(c[0]), json.formatted("x".repeat(max))).andExpect(status().isOk());
                send(patch(c[0]), json.formatted("x".repeat(min - 1))).andExpect(status().isBadRequest());
                send(patch(c[0]), json.formatted("x".repeat(max + 1))).andExpect(status().isBadRequest());
                // An em space and a no-break space, and a NUL that must not be trimmed away
                send(patch(c[0]), json.formatted("\\u2003\\u00a0".repeat(min))).andExpect(status().isBadRequest());
                send(patch(c[0]), json.formatted("x".repeat(min) + "\\u0000")).andExpect(status().isBadRequest());
            }
            send(patch(c[0]), "{\"tags\":[\"  %s  \"]}".formatted("x".repeat(40))).andExpect(status().isOk());
            send(patch(c[0]), "{\"tags\":[\"%s\"]}".formatted("x".repeat(41))).andExpect(status().isBadRequest());
            send(patch(c[0]), tags(10)).andExpect(status().isOk()).andExpect(jsonPath("$.tags", hasSize(10)));
            send(patch(c[0]), tags(11)).andExpect(status().isBadRequest());
        }
        // POST and PUT have their own DTOs
        String profileBody = "{\"shopName\":\"%s\",\"email\":\"%s\",\"description\":\"%s\",\"tags\":[\"%s\"]}"
                .formatted("x".repeat(101), emailOfLength(255), "x".repeat(1001), "x".repeat(41));
        String listingBody = "{\"name\":\"%s\",\"description\":\"%s\",\"tags\":[\"%s\"],\"ownerId\":%d}"
                .formatted("x".repeat(101), "x".repeat(1001), "x".repeat(41), profileId);
        for (MockHttpServletRequestBuilder request : List.of(post("/api/profiles"), put(profile))) {
            send(request, profileBody).andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.errors.keys()", containsInAnyOrder("shopName", "email", "description", "tags[0]")));
        }
        for (MockHttpServletRequestBuilder request : List.of(post("/api/listings"), put(listing))) {
            send(request, listingBody).andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.errors.keys()", containsInAnyOrder("name", "description", "tags[0]")));
        }
        for (MockHttpServletRequestBuilder request : List.of(post("/api/profiles"), put(profile))) {
            send(request, PADDED_PROFILE.formatted("a", "new" + email, "a\\u0000b")).andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.errors.keys()", containsInAnyOrder("shopName", "tags[0]")));
        }
        for (MockHttpServletRequestBuilder request : List.of(post("/api/listings"), put(listing))) {
            send(request, PADDED_LISTING.formatted("a", "a\\u0000b", profileId)).andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.errors.keys()", containsInAnyOrder("name", "tags[0]")));
        }
        send(patch(profile), "{\"email\":\"" + emailOfLength(254) + "\"}").andExpect(status().isOk());
        send(patch(profile), "{\"email\":\"" + emailOfLength(255) + "\"}").andExpect(status().isBadRequest());
    }

    @Test
    void postAndPutStoreTrimmedText() throws Exception {
        int n = 0;
        for (MockHttpServletRequestBuilder request : List.of(post("/api/profiles"), put("/api/profiles/" + profileId))) {
            send(request, PADDED_PROFILE.formatted("Shop", n++ + email, "mugs")).andExpect(status().is2xxSuccessful())
                    .andExpect(jsonPath("$.shopName").value("Shop"))
                    .andExpect(jsonPath("$.description").value("Some text"))
                    .andExpect(jsonPath("$.tags", contains("mugs")));
        }
        for (MockHttpServletRequestBuilder request : List.of(post("/api/listings"), put("/api/listings/" + listingId))) {
            send(request, PADDED_LISTING.formatted("Mug", "mugs", profileId)).andExpect(status().is2xxSuccessful())
                    .andExpect(jsonPath("$.name").value("Mug"))
                    .andExpect(jsonPath("$.description").value("Some text"))
                    .andExpect(jsonPath("$.tags", contains("mugs")));
        }
    }

    /** 64 of these letters fit in an email of 254 characters, but each becomes two characters in lower case. */
    @Test
    void emailThatIsTooLongInLowerCaseIsRejected() throws Exception {
        String address = "\u0130".repeat(64) + emailOfLength(254).substring(64);

        isError(send(patch("/api/profiles/" + profileId), "{\"email\":\"" + address + "\"}"), 400,
                "/api/profiles/" + profileId);
    }

    @Test
    void emptyPatchChangesNothing() throws Exception {
        for (String url : new String[]{"/api/profiles/" + profileId, "/api/listings/" + listingId}) {
            String before = body(read(url));
            send(patch(url), "{}").andExpect(status().isOk()).andExpect(content().json(before, JsonCompareMode.STRICT));
            read(url).andExpect(content().json(before, JsonCompareMode.STRICT));
        }
    }

    @Test
    void emptyTagsArrayRemovesTheTagsOfAListing() throws Exception {
        send(patch("/api/listings/" + listingId), "{\"tags\":[]}").andExpect(status().isOk());

        read("/api/listings/" + listingId).andExpect(jsonPath("$.tags", empty()));
    }

    @Test
    void listsStayInIdOrderAfterAnUpdate() throws Exception {
        int second = id(send(post("/api/listings"),
                "{\"name\":\"Mug\",\"description\":\"Text.\",\"tags\":[\"%s\"],\"ownerId\":%d}"
                        .formatted(drinkware, profileId)).andExpect(status().isCreated()));
        send(patch("/api/listings/" + listingId), "{\"name\":\"New\"}").andExpect(status().isOk());

        read("/api/listings/by-owner/" + profileId).andExpect(jsonPath("$.content[*].id", contains(listingId, second)));
        read("/api/listings/search?tag=" + drinkware).andExpect(jsonPath("$.content[*].id", contains(listingId, second)));
            }

    @Test
    void emailsThatDifferOnlyInDotlessIAreDifferent() throws Exception {
        createProfile("i" + run + "@example.test");
        createProfile("\u0131" + run + "@example.test");
    }

    @ParameterizedTest
    @CsvSource({"/api/profiles", "/api/profiles/search", "/api/listings", "/api/listings/search",
            "/api/listings/by-owner/%d"})
    void allCollectionsArePaged(String url) throws Exception {
        for (int i = 1; i <= 2; i++) {
            createProfile("page" + i + run + "@example.test", ceramics);
            createListing(ceramics);
        }
        createListing(ceramics);
        String path = url.formatted(profileId);
        String tag = url.contains("search") ? "&tag=" + ceramics : "";
        // Three records match a search. The other collections can hold older rows too.
        int total = (int) total(read(path + "?size=1" + tag));
        int pages = (total + 1) / 2;
        List<Integer> all = new ArrayList<>();
        for (int page = 0; page < pages; page++) {
            ResultActions result = read(path + "?size=2&page=" + page + tag)
                    .andExpect(jsonPath("$.*", hasSize(7)))
                    .andExpect(jsonPath("$.page").value(page))
                    .andExpect(jsonPath("$.size").value(2))
                    .andExpect(jsonPath("$.totalElements").value(total))
                    .andExpect(jsonPath("$.totalPages").value(pages))
                    .andExpect(jsonPath("$.first").value(page == 0))
                    .andExpect(jsonPath("$.last").value(page == pages - 1));
            all.addAll(JsonPath.read(body(result), "$.content[*].id"));
        }
        assertThat(all).hasSize(total).isSorted().doesNotHaveDuplicates();
        if (!tag.isEmpty()) {
            assertThat(total).isEqualTo(3);
        }

        // Out of range, also where page * size is more than an int
        for (int page : new int[]{pages, Integer.MAX_VALUE}) {
            for (int size : new int[]{2, 100}) {
                read(path + "?size=" + size + "&page=" + Math.max(page, pages) + tag)
                        .andExpect(jsonPath("$.content", empty()))
                        .andExpect(jsonPath("$.page").value(page))
                        .andExpect(jsonPath("$.totalElements").value(total))
                        .andExpect(jsonPath("$.first").value(false))
                        .andExpect(jsonPath("$.last").value(true));
            }
        }
        read(path + "?" + tag).andExpect(jsonPath("$.page").value(0)).andExpect(jsonPath("$.size").value(10));

        for (String bad : new String[]{"page=-1", "page=x", "page=2147483648", "size=0", "size=101", "size=1.5"}) {
            String name = bad.substring(0, 4);
            isError(mvc.perform(get(path + "?" + bad + tag)), 400, path)
                    .andExpect(jsonPath("$.errors", allOf(aMapWithSize(1), hasKey(name))));
        }
    }

    @Test
    void collectionsWithoutMatchesAreFirstAndLastPage() throws Exception {
        int emptyShop = createProfile("empty" + run + "@example.test");
        for (String url : new String[]{"/api/profiles/search?tag=none" + run, "/api/listings/search?tag=none" + run,
                "/api/listings/by-owner/" + emptyShop + "?size=10"}) {
            for (int page : new int[]{0, 5}) {
                read(url + "&page=" + page).andExpect(content().json("""
                        {"content":[],"page":%d,"size":10,"totalElements":0,"totalPages":0,"first":true,"last":true}
                        """.formatted(page), JsonCompareMode.STRICT));
            }
        }
    }

    @Test
    void searchCountsARecordOnceWhenTwoOfItsTagsMatch() throws Exception {
        String twice = "{\"tags\":[\"%s\",\"%s\"]}".formatted(ceramics, ceramics.toUpperCase());
        send(patch("/api/profiles/" + profileId), twice).andExpect(status().isOk());
        send(patch("/api/listings/" + listingId), twice).andExpect(status().isOk());

        for (String url : new String[]{"/api/profiles/search", "/api/listings/search"}) {
            // A full page, so the total comes from the count query
            read(url + "?size=1&tag=" + ceramics)
                    .andExpect(jsonPath("$.content", hasSize(1)))
                    .andExpect(jsonPath("$.totalElements").value(1))
                    .andExpect(jsonPath("$.last").value(true));
        }
    }

    @Test
    void invalidParametersAreRejected() throws Exception {
        for (String url : new String[]{"/api/profiles", "/api/listings"}) {
            for (String id : new String[]{"abc", " ", "0", "-1", "9223372036854775808"}) {
                String path = url + "/" + id.replace(" ", "%20");
                isError(mvc.perform(get(URI.create(path))), 400, path).andExpect(jsonPath("$.errors.id").exists());
                isError(send(patch(URI.create(path)), "{}"), 400, path).andExpect(jsonPath("$.errors.id").exists());
            }
            String search = url + "/search";
            isError(mvc.perform(get(search)), 400, search).andExpect(jsonPath("$.errors.tag").value("is required"));
            for (String tag : new String[]{"", "  ", "a\0b", "x".repeat(41)}) {
                isError(mvc.perform(get(search).param("tag", tag)), 400, search)
                        .andExpect(jsonPath("$.errors.tag").exists());
            }
            mvc.perform(get(search).param("tag", "  " + "x".repeat(40) + "  ")).andExpect(status().isOk());
            mvc.perform(get(search).param("tag", "\u2003" + (url.endsWith("profiles") ? ceramics : drinkware) + "\u00a0"))
                    .andExpect(jsonPath("$.totalElements").value(1));
        }
        read("/api/profiles/search?tag=  " + ceramics + "  ").andExpect(jsonPath("$.totalElements").value(1));
        String owner = "/api/listings/by-owner/0";
        isError(mvc.perform(get(owner)), 400, owner).andExpect(jsonPath("$.errors.ownerId").exists());
    }

    @Test
    void invalidIdAndBodyAreReportedTogether() throws Exception {
        send(put("/api/profiles/0"), "{\"shopName\":\"Shop\",\"email\":\"x\",\"description\":\"Text.\",\"tags\":[]}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.keys()", containsInAnyOrder("id", "email")));
    }

    @Test
    void errorsHaveTheSameShape() throws Exception {
        String missing = "/api/profiles/" + UNKNOWN_ID;
        isError(mvc.perform(get(missing)), 404, missing)
                .andExpect(jsonPath("$.message").value("Seller profile " + UNKNOWN_ID + " not found"))
                .andExpect(jsonPath("$.errors", anEmptyMap()));
        isError(mvc.perform(get("/api/nothing")), 404, "/api/nothing");
        isError(mvc.perform(delete("/api/profiles")), 405, "/api/profiles")
                .andExpect(header().string("Allow", allOf(containsString("GET"), containsString("POST"))));
        isError(mvc.perform(post("/api/profiles").contentType(MediaType.TEXT_PLAIN).content("x")), 415, "/api/profiles");
        String profile = "/api/profiles/" + profileId;
        send(patch(profile), "{\"email\":null}").andExpect(jsonPath("$.errors.email").value("must not be null"));
        send(patch(profile), "{\"tags\":\"x\"}").andExpect(jsonPath("$.errors.tags").value("has the wrong type"));
        send(patch("/api/listings/" + listingId), "{\"ownerId\":99999999999999999999}")
                .andExpect(jsonPath("$.errors.ownerId").value("is out of range"));
        isError(mvc.perform(get("/api/profiles").accept(MediaType.APPLICATION_XML)), 406, "/api/profiles");
    }

    @Test
    void writeThatDoesNotAcceptJsonChangesNothing() throws Exception {
        for (String url : new String[]{"/api/profiles/" + profileId, "/api/listings/" + listingId}) {
            String before = body(read(url));
            for (String accept : new String[]{"application/xml", "application/json;charset=utf-16"}) {
                isError(send(patch(url).header("Accept", accept), "{\"description\":\"Changed\"}"), 406, url);
            }
            read(url).andExpect(content().json(before, JsonCompareMode.STRICT));
        }
    }

    @Test
    void emojiIsStored() throws Exception {
        send(patch("/api/listings/" + listingId), "{\"name\":\"Mug \\ud83c\\udf75\"}").andExpect(status().isOk());
        read("/api/listings/" + listingId).andExpect(jsonPath("$.name").value("Mug \ud83c\udf75"));
    }

    @Test
    void unknownOwnerLeavesTheListingUnchanged() throws Exception {
        String listing = "/api/listings/" + listingId;
        String before = body(read(listing));
        send(patch(listing), "{\"name\":\"New name\",\"ownerId\":" + UNKNOWN_ID + "}").andExpect(status().isNotFound());
        send(put(listing), "{\"name\":\"New name\",\"description\":\"Text.\",\"tags\":[],\"ownerId\":" + UNKNOWN_ID + "}")
                .andExpect(status().isNotFound());
        read(listing).andExpect(content().json(before, JsonCompareMode.STRICT));
    }

    @Test
    void missingRecordsAndOwnersAreNotFound() throws Exception {
        String profile = "/api/profiles/" + UNKNOWN_ID;
        String listing = "/api/listings/" + UNKNOWN_ID;
        mvc.perform(get(profile)).andExpect(status().isNotFound());
        mvc.perform(get(listing)).andExpect(status().isNotFound());
        send(patch(profile), "{}").andExpect(status().isNotFound());
        send(patch(listing), "{}").andExpect(status().isNotFound());
        send(put(profile), "{\"shopName\":\"Shop\",\"email\":\"a@example.test\",\"description\":\"Text.\",\"tags\":[]}")
                .andExpect(status().isNotFound());
        send(put(listing), "{\"name\":\"Mug\",\"description\":\"Text.\",\"tags\":[],\"ownerId\":%d}".formatted(profileId))
                .andExpect(status().isNotFound());
        send(post("/api/listings"), "{\"name\":\"Mug\",\"description\":\"Text.\",\"tags\":[],\"ownerId\":" + UNKNOWN_ID + "}")
                .andExpect(status().isNotFound());
    }

    private int createProfile(String email, String... tags) throws Exception {
        return id(send(post("/api/profiles"),
                "{\"shopName\":\"Shop\",\"email\":\"%s\",\"description\":\"Text.\",\"tags\":%s}"
                        .formatted(email, quoted(tags))).andExpect(status().isCreated()));
    }

    private int createListing(String... tags) throws Exception {
        return id(send(post("/api/listings"),
                "{\"name\":\"Mug\",\"description\":\"Text.\",\"tags\":%s,\"ownerId\":%d}"
                        .formatted(quoted(tags), profileId)).andExpect(status().isCreated()));
    }

    private static String quoted(String... tags) {
        return Arrays.stream(tags).map(tag -> "\"" + tag + "\"").toList().toString();
    }

    private static String tags(int count) {
        return "{\"tags\":" + quoted(IntStream.range(0, count).mapToObj(i -> "tag" + i).toArray(String[]::new)) + "}";
    }

    /** A valid address: 64 characters, @, and a domain of labels with at most 63 characters. */
    private static String emailOfLength(int length) {
        String domain = ("d".repeat(60) + ".").repeat(4).substring(0, length - 65 - 5) + ".test";
        return "x".repeat(64) + "@" + domain;
    }

    /** Checks the parts that every error has in common. */
    private static ResultActions isError(ResultActions result, int status, String path) throws Exception {
        return result.andExpect(status().is(status))
                .andExpect(content().contentType(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.*", hasSize(4)))
                .andExpect(jsonPath("$.status").value(status))
                .andExpect(jsonPath("$.message", not(blankOrNullString())))
                .andExpect(jsonPath("$.path").value(path))
                .andExpect(jsonPath("$.errors").isMap());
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

    /** The newest records, whatever else the database holds. */
    private ResultActions readLastPage(String url) throws Exception {
        long total = total(read(url + "?size=1"));
        return read(url + "?size=100&page=" + (total - 1) / 100);
    }

    private static long total(ResultActions page) throws Exception {
        return ((Number) JsonPath.read(body(page), "$.totalElements")).longValue();
    }

    private static String body(ResultActions result) throws Exception {
        return result.andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
    }

    private static int id(ResultActions created) throws Exception {
        return JsonPath.read(created.andReturn().getResponse().getContentAsString(), "$.id");
    }
}
