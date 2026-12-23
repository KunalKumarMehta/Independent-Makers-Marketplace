package edu.sst.independentmakersmarketplace;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;

import static org.assertj.core.api.Assertions.assertThat;

/** Requests that the real server handles differently from MockMvc. */
// The tests call localhost, whatever SERVER_ADDRESS is
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = "server.address=127.0.0.1")
class HttpServerTests {

    @LocalServerPort int port;

    @Test
    void undecodableQueryIsABadRequest() throws Exception {
        HttpResponse<String> response = send(request("/api/profiles/search?tag=%ff"));

        assertThat(response.statusCode()).isEqualTo(400);
        assertThat(response.body()).isEqualTo(
                "{\"status\":400,\"message\":\"Malformed request\",\"path\":\"/api/profiles/search\",\"errors\":{}}");
    }

    @Test
    void multipartBodyIsAnUnsupportedMediaType() throws Exception {
        HttpResponse<String> response = send(request("/api/profiles").header("Content-Type", "multipart/form-data")
                .POST(HttpRequest.BodyPublishers.ofString("x")));

        assertThat(response.statusCode()).isEqualTo(415);
        assertThat(response.body()).contains("\"status\":415");
    }

    @ParameterizedTest
    @CsvSource({"POST, /api/profiles", "PUT, /api/profiles/1", "PATCH, /api/profiles/1",
            "POST, /api/listings", "PUT, /api/listings/1", "PATCH, /api/listings/1"})
    void wildcardContentTypeIsAnUnsupportedMediaType(String method, String path) throws Exception {
        HttpResponse<String> response = send(request(path).header("Content-Type", "*/*")
                .method(method, HttpRequest.BodyPublishers.ofString("{}")));

        assertThat(response.statusCode()).isEqualTo(415);
        assertThat(response.body()).contains("\"status\":415");
    }

    private HttpRequest.Builder request(String path) {
        return HttpRequest.newBuilder(URI.create("http://localhost:" + port + path));
    }

    private static HttpResponse<String> send(HttpRequest.Builder request) throws Exception {
        return HttpClient.newHttpClient().send(request.build(), HttpResponse.BodyHandlers.ofString());
    }
}
