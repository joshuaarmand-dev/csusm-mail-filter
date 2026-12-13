package edu.csusm.mailfilter.service;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Comparator;
import java.util.stream.Stream;

/**
 * The "Keep me signed in" session saved on this computer.
 *
 * <p>By default nothing is saved: the app keeps the Google sign-in in memory
 * and it's gone when the app closes. Only when the user ticks "Keep me signed
 * in on this computer" is the session written to
 * {@code ~/.csusm-filter/saved-sign-in}, readable by the user's account only.</p>
 */
public final class SavedSignIn {

    /** File the Google client library writes the session into. */
    static final String STORED_CREDENTIAL = "StoredCredential";

    /** Google's endpoint for cancelling a sign-in. */
    static final String REVOKE_URL = "https://oauth2.googleapis.com/revoke";

    private SavedSignIn() {
    }

    /** Where a remembered session is kept. */
    public static Path directory(Path home) {
        return ClientSecretsLocator.appDirectory(home).resolve("saved-sign-in");
    }

    /**
     * Where versions before "Keep me signed in" existed saved the session
     * automatically, without asking. Removed on startup.
     */
    static Path legacyDirectory(Path home) {
        return ClientSecretsLocator.appDirectory(home).resolve("tokens");
    }

    /** True if the user chose "Keep me signed in" and a session is saved. */
    public static boolean exists(Path home) {
        return Files.isRegularFile(directory(home).resolve(STORED_CREDENTIAL));
    }

    /** Deletes the saved session, if any. Returns true if something was deleted. */
    public static boolean forget(Path home) {
        return deleteRecursively(directory(home));
    }

    /**
     * Deletes a session saved by an older version that never asked. Returns
     * true if one was found. The user signs in again and chooses whether to
     * be remembered.
     */
    public static boolean removeLegacy(Path home) {
        return deleteRecursively(legacyDirectory(home));
    }

    /**
     * Asks Google to cancel a sign-in, so a token copied off this computer
     * stops working too. Best effort: returns false if Google can't be
     * reached, and never throws.
     */
    public static boolean revoke(String token) {
        if (token == null || token.isBlank()) {
            return false;
        }

        try {
            HttpClient client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(4)).build();
            HttpRequest request = revokeRequest(token);
            HttpResponse<Void> response = client.send(request, HttpResponse.BodyHandlers.discarding());
            return response.statusCode() == 200;
        } catch (IOException e) {
            return false;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return false;
        }
    }

    /** The revoke request. The token goes in the body, never in the URL, so it can't end up in logs. */
    static HttpRequest revokeRequest(String token) {
        return HttpRequest.newBuilder(URI.create(REVOKE_URL))
                .timeout(Duration.ofSeconds(5))
                .header("Content-Type", "application/x-www-form-urlencoded")
                .POST(HttpRequest.BodyPublishers.ofString("token=" + URLEncoder.encode(token, StandardCharsets.UTF_8)))
                .build();
    }

    private static boolean deleteRecursively(Path path) {
        if (!Files.exists(path)) {
            return false;
        }

        try (Stream<Path> paths = Files.walk(path)) {
            for (Path p : paths.sorted(Comparator.reverseOrder()).toList()) {
                Files.deleteIfExists(p);
            }

            return true;
        } catch (IOException e) {
            return false;
        }
    }
}
