package app.reminders;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpRequest.BodyPublishers;
import java.net.http.HttpResponse;

/** A visitor who has just created an account, for tests that send requests as that user. */
record SignedInClient(int port, String sessionCookie) {
    private static final String TOKEN = "3f1c9a52-6f0e-4a4e-9d55-2f4b8f7d0c11"; // cookie and header only have to match
    private static final HttpClient HTTP = HttpClient.newHttpClient();

    static SignedInClient signUp(int port, String email) throws IOException, InterruptedException {
        var response = HTTP.send(
                HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/api/account"))
                        .header("Content-Type", "application/json")
                        .header("Cookie", "XSRF-TOKEN=" + TOKEN)
                        .header("X-XSRF-TOKEN", TOKEN)
                        .POST(BodyPublishers.ofString("{\"email\":\"" + email + "\",\"password\":\"abcd1234\"}"))
                        .build(),
                HttpResponse.BodyHandlers.discarding());
        String cookie = response.headers().allValues("set-cookie").stream()
                .filter(c -> c.startsWith("SESSION="))
                .findFirst()
                .orElseThrow(() -> new AssertionError("no session cookie, status " + response.statusCode()));
        return new SignedInClient(port, cookie.substring(0, cookie.indexOf(';')));
    }

    HttpResponse<String> get(String path) throws IOException, InterruptedException {
        return HTTP.send(
                HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
                        .header("Cookie", sessionCookie)
                        .build(),
                HttpResponse.BodyHandlers.ofString());
    }

    HttpResponse<String> post(String path, String json) throws IOException, InterruptedException {
        return HTTP.send(
                HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
                        .header("Content-Type", "application/json")
                        .header("Cookie", sessionCookie + "; XSRF-TOKEN=" + TOKEN)
                        .header("X-XSRF-TOKEN", TOKEN)
                        .POST(BodyPublishers.ofString(json))
                        .build(),
                HttpResponse.BodyHandlers.ofString());
    }

    HttpResponse<String> delete(String path) throws IOException, InterruptedException {
        return HTTP.send(
                HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
                        .header("Cookie", sessionCookie + "; XSRF-TOKEN=" + TOKEN)
                        .header("X-XSRF-TOKEN", TOKEN)
                        .DELETE()
                        .build(),
                HttpResponse.BodyHandlers.ofString());
    }

    HttpResponse<String> put(String path, String json) throws IOException, InterruptedException {
        return HTTP.send(
                HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
                        .header("Content-Type", "application/json")
                        .header("Cookie", sessionCookie + "; XSRF-TOKEN=" + TOKEN)
                        .header("X-XSRF-TOKEN", TOKEN)
                        .PUT(BodyPublishers.ofString(json))
                        .build(),
                HttpResponse.BodyHandlers.ofString());
    }
}
