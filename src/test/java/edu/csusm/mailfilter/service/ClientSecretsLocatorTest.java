package edu.csusm.mailfilter.service;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.FileNotFoundException;
import java.io.IOException;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermissions;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ClientSecretsLocatorTest {

    @TempDir
    Path home;

    @Test
    void usesTheFileInTheAppFolder() throws IOException {
        Path file = write(home.resolve(".csusm-filter").resolve("credentials.json"));

        assertEquals(file, ClientSecretsLocator.locate(Map.of(), home));
    }

    @Test
    void environmentVariableWins() throws IOException {
        write(home.resolve(".csusm-filter").resolve("credentials.json"));
        Path custom = write(home.resolve("secrets").resolve("google.json"));

        Path found = ClientSecretsLocator.locate(Map.of(ClientSecretsLocator.ENV_VAR, custom.toString()), home);

        assertEquals(custom, found);
    }

    @Test
    void missingFileExplainsWhereToPutIt() {
        String message = messageOf(() -> ClientSecretsLocator.locate(Map.of(), home));

        assertTrue(message.contains(home.resolve(".csusm-filter").resolve("credentials.json").toString()), message);
        assertTrue(message.contains(ClientSecretsLocator.ENV_VAR), message);
    }

    @Test
    void environmentVariablePointingNowhereIsReported() {
        String message = messageOf(() -> ClientSecretsLocator.locate(
                Map.of(ClientSecretsLocator.ENV_VAR, home.resolve("nope.json").toString()), home));

        assertTrue(message.contains("no file there"), message);
    }

    @Test
    void secretFileIsMadeOwnerOnly() throws IOException {
        if (!FileSystems.getDefault().supportedFileAttributeViews().contains("posix")) {
            return; // Windows: nothing to check
        }

        Path file = write(home.resolve("credentials.json"));
        Files.setPosixFilePermissions(file, PosixFilePermissions.fromString("rw-r--r--"));

        assertTrue(ClientSecretsLocator.restrictToOwner(file));
        assertEquals("rw-------", PosixFilePermissions.toString(Files.getPosixFilePermissions(file)));
        assertTrue(!ClientSecretsLocator.restrictToOwner(file), "already owner-only: nothing to change");
    }

    private interface Locate {
        Path run() throws FileNotFoundException;
    }

    private static String messageOf(Locate locate) {
        try {
            locate.run();
        } catch (FileNotFoundException e) {
            return e.getMessage();
        }

        throw new AssertionError("expected FileNotFoundException");
    }

    private static Path write(Path file) throws IOException {
        Files.createDirectories(file.getParent());
        Files.writeString(file, "{\"installed\":{}}");
        return file;
    }
}
