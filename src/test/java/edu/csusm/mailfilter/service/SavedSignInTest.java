package edu.csusm.mailfilter.service;

import com.google.api.client.util.store.MemoryDataStoreFactory;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.net.http.HttpRequest;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SavedSignInTest {

    @TempDir
    Path home;

    @Test
    void nothingIsSavedByDefault() {
        assertFalse(SavedSignIn.exists(home));
    }

    @Test
    void savedSessionIsDetected() throws IOException {
        saveSession();

        assertTrue(SavedSignIn.exists(home));
    }

    @Test
    void forgetDeletesTheSavedSession() throws IOException {
        saveSession();

        assertTrue(SavedSignIn.forget(home));
        assertFalse(SavedSignIn.exists(home));
        assertFalse(Files.exists(SavedSignIn.directory(home)), "the whole folder should be gone");
    }

    @Test
    void forgetWithNothingSavedIsHarmless() {
        assertFalse(SavedSignIn.forget(home));
    }

    @Test
    void sessionSavedByOldVersionsIsRemoved() throws IOException {
        Path legacy = SavedSignIn.legacyDirectory(home).resolve(SavedSignIn.STORED_CREDENTIAL);
        Files.createDirectories(legacy.getParent());
        Files.writeString(legacy, "old token");

        assertTrue(SavedSignIn.removeLegacy(home));
        assertFalse(Files.exists(SavedSignIn.legacyDirectory(home)));
        assertFalse(SavedSignIn.removeLegacy(home), "second time there's nothing to remove");
    }

    @Test
    void removingLegacyKeepsAKeptSignInAndCredentials() throws IOException {
        saveSession();
        Path credentials = home.resolve(".csusm-filter").resolve("credentials.json");
        Files.writeString(credentials, "{}");
        Files.createDirectories(SavedSignIn.legacyDirectory(home));

        SavedSignIn.removeLegacy(home);

        assertTrue(SavedSignIn.exists(home));
        assertTrue(Files.exists(credentials));
    }

    @Test
    void revokeSendsTheTokenInTheBodyNotTheUrl() {
        HttpRequest request = SavedSignIn.revokeRequest("secret-token/+=");

        assertEquals("POST", request.method());
        assertEquals(SavedSignIn.REVOKE_URL, request.uri().toString());
        assertFalse(request.uri().toString().contains("secret-token"));
        assertEquals("application/x-www-form-urlencoded", request.headers().firstValue("Content-Type").orElse(""));
    }

    @Test
    void revokeWithNoTokenDoesNothing() {
        assertFalse(SavedSignIn.revoke(null));
        assertFalse(SavedSignIn.revoke(" "));
    }

    @Test
    void notRememberingKeepsTheSessionInMemoryOnly() throws IOException {
        assertTrue(GmailService.sessionStore(false) instanceof MemoryDataStoreFactory);
    }

    @Test
    void newServiceDoesNotRememberUntilAsked() {
        GmailService service = new GmailService();

        assertFalse(service.isRemembered());
        assertFalse(service.isSignedIn());

        service.setRememberMe(true);
        assertTrue(service.isRemembered());
    }

    private void saveSession() throws IOException {
        Path file = SavedSignIn.directory(home).resolve(SavedSignIn.STORED_CREDENTIAL);
        Files.createDirectories(file.getParent());
        Files.writeString(file, "session");
    }
}
