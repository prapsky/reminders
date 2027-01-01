package app.reminders.support;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpRequest.BodyPublishers;
import java.net.http.HttpResponse;

public record SignedInClient(int port, String sessionCookie) {
    private static final String ANY_TOKEN = "3f1c9a52-6f0e-4a4e-9d55-2f4b8f7d0c11";
    private static final HttpClient HTTP = HttpClient.newHttpClient();

    public static SignedInClient signUp(int port, String email) throws IOException, InterruptedException {
        var response = HTTP.send(
                HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/api/account"))
                        .header("Content-Type", "application/json")
                        .header("Cookie", "XSRF-TOKEN=" + ANY_TOKEN)
                        .header("X-XSRF-TOKEN", ANY_TOKEN)
                        .POST(BodyPublishers.ofString("{\"email\":\"" + email + "\",\"password\":\"abcd1234\"}"))
                        .build(),
                HttpResponse.BodyHandlers.discarding());
        String cookie = response.headers().allValues("set-cookie").stream()
                .filter(c -> c.startsWith("SESSION="))
                .findFirst()
                .orElseThrow(() -> new AssertionError("no session cookie, status " + response.statusCode()));
        return new SignedInClient(port, cookie.substring(0, cookie.indexOf(';')));
    }

    public HttpResponse<String> get(String path) throws IOException, InterruptedException {
        return HTTP.send(
                HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
                        .header("Cookie", sessionCookie)
                        .build(),
                HttpResponse.BodyHandlers.ofString());
    }

    public HttpResponse<String> post(String path, String json) throws IOException, InterruptedException {
        return HTTP.send(
                HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
                        .header("Content-Type", "application/json")
                        .header("Cookie", sessionCookie + "; XSRF-TOKEN=" + ANY_TOKEN)
                        .header("X-XSRF-TOKEN", ANY_TOKEN)
                        .POST(BodyPublishers.ofString(json))
                        .build(),
                HttpResponse.BodyHandlers.ofString());
    }

    public HttpResponse<String> delete(String path) throws IOException, InterruptedException {
        return HTTP.send(
                HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
                        .header("Cookie", sessionCookie + "; XSRF-TOKEN=" + ANY_TOKEN)
                        .header("X-XSRF-TOKEN", ANY_TOKEN)
                        .DELETE()
                        .build(),
                HttpResponse.BodyHandlers.ofString());
    }

    public HttpResponse<String> put(String path, String json) throws IOException, InterruptedException {
        return HTTP.send(
                HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
                        .header("Content-Type", "application/json")
                        .header("Cookie", sessionCookie + "; XSRF-TOKEN=" + ANY_TOKEN)
                        .header("X-XSRF-TOKEN", ANY_TOKEN)
                        .PUT(BodyPublishers.ofString(json))
                        .build(),
                HttpResponse.BodyHandlers.ofString());
    }
}
