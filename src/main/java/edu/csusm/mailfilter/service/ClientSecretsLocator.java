package edu.csusm.mailfilter.service;

import java.io.FileNotFoundException;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermission;
import java.util.EnumSet;
import java.util.Map;
import java.util.Set;

/**
 * Finds the Google OAuth client file (credentials.json) <em>outside</em> the
 * project, so it can never be committed to git or packed into a jar or .app
 * that gets shared.
 *
 * <p>Looked for, in order:</p>
 * <ol>
 *     <li>the path in the {@value #ENV_VAR} environment variable</li>
 *     <li>{@code ~/.csusm-filter/credentials.json}</li>
 * </ol>
 *
 * <p>It is deliberately <strong>not</strong> read from the classpath
 * (src/main/resources) any more: anything there ends up inside every build.</p>
 */
public final class ClientSecretsLocator {

    /** Environment variable that can point at the credentials file. */
    public static final String ENV_VAR = "CSUSM_FILTER_CREDENTIALS";

    static final String FILE_NAME = "credentials.json";

    private ClientSecretsLocator() {
    }

    /** The app's private folder in the user's home directory. */
    public static Path appDirectory(Path home) {
        return home.resolve(".csusm-filter");
    }

    /**
     * Returns the credentials file to use.
     *
     * @throws FileNotFoundException with setup instructions when there is none
     */
    public static Path locate(Map<String, String> env, Path home) throws FileNotFoundException {
        String fromEnv = env.get(ENV_VAR);

        if (fromEnv != null && !fromEnv.isBlank()) {
            Path path = Path.of(fromEnv.strip());

            if (Files.isRegularFile(path)) {
                return path;
            }

            throw new FileNotFoundException(ENV_VAR + " points to " + path + ", but there is no file there.");
        }

        Path defaultPath = appDirectory(home).resolve(FILE_NAME);

        if (Files.isRegularFile(defaultPath)) {
            return defaultPath;
        }

        throw new FileNotFoundException(
                "Google credentials not found. Save your OAuth client file as " + defaultPath
                        + " (or set " + ENV_VAR + " to its path). It is kept outside the project on purpose, "
                        + "so it can't be committed or bundled into a build.");
    }

    /**
     * Makes a secret file readable by its owner only (chmod 600), where the
     * file system supports it. Other accounts on the same computer then can't
     * read the client secret. Does nothing on Windows.
     *
     * @return true if permissions were changed
     */
    public static boolean restrictToOwner(Path file) {
        try {
            Set<PosixFilePermission> current = Files.getPosixFilePermissions(file);
            Set<PosixFilePermission> ownerOnly = EnumSet.of(PosixFilePermission.OWNER_READ, PosixFilePermission.OWNER_WRITE);

            if (current.equals(ownerOnly)) {
                return false;
            }

            Files.setPosixFilePermissions(file, ownerOnly);
            return true;
        } catch (UnsupportedOperationException | IOException e) {
            return false;
        }
    }
}
