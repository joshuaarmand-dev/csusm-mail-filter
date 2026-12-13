package edu.csusm.mailfilter.service;

import com.google.api.client.auth.oauth2.AuthorizationCodeRequestUrl;
import com.google.api.client.auth.oauth2.Credential;
import com.google.api.client.extensions.java6.auth.oauth2.AuthorizationCodeInstalledApp;
import com.google.api.client.extensions.jetty.auth.oauth2.LocalServerReceiver;
import com.google.api.client.googleapis.auth.oauth2.GoogleAuthorizationCodeFlow;
import com.google.api.client.googleapis.auth.oauth2.GoogleClientSecrets;
import com.google.api.client.googleapis.batch.BatchRequest;
import com.google.api.client.googleapis.batch.json.JsonBatchCallback;
import com.google.api.client.googleapis.javanet.GoogleNetHttpTransport;
import com.google.api.client.googleapis.json.GoogleJsonError;
import com.google.api.client.http.HttpHeaders;
import com.google.api.client.json.JsonFactory;
import com.google.api.client.json.gson.GsonFactory;
import com.google.api.client.util.store.DataStoreFactory;
import com.google.api.client.util.store.FileDataStoreFactory;
import com.google.api.client.util.store.MemoryDataStoreFactory;
import com.google.api.services.gmail.Gmail;
import com.google.api.services.gmail.GmailScopes;
import com.google.api.services.gmail.model.ListMessagesResponse;
import com.google.api.services.gmail.model.Message;

import java.io.IOException;
import java.io.Reader;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BiConsumer;

public class GmailService {
    private static final String APPLICATION_NAME = "CSUSM Mail Filter (Gmail)";
    private static final JsonFactory JSON_FACTORY = GsonFactory.getDefaultInstance();

    /**
     * Read-only access is all the app needs.
     */
    private static final List<String> SCOPES = List.of(GmailScopes.GMAIL_READONLY);

    /** The most ids Gmail returns from one messages.list call. */
    static final int MAX_PAGE_SIZE = 500;

    /**
     * Messages downloaded per HTTP request. Gmail allows up to 100, but
     * recommends 50 or fewer because larger batches tend to be rate limited.
     */
    static final int BATCH_SIZE = 50;

    /** Attempts per message before giving up on it (the first try plus retries). */
    static final int MAX_ATTEMPTS = 4;

    /** How many downloaded messages to keep in memory between scans. */
    static final int CACHE_LIMIT = 2000;

    private Gmail gmail;
    private Credential credential;
    private String accountEmail;
    private final Object gmailLock = new Object();

    /** Whether the sign-in is saved on this computer. Off unless the user asks. */
    private boolean rememberMe;

    /**
     * Messages already downloaded, by id. A Gmail message's content never
     * changes, so a second scan only downloads mail that arrived since the first.
     */
    private final Map<String, Message> cache = new LinkedHashMap<>(16, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, Message> eldest) {
            return size() > CACHE_LIMIT;
        }
    };

    /** The messages a fetch returned, plus the ids that still failed after retrying. */
    public record FetchResult(List<Message> messages, List<String> failedIds) {
    }

    public List<Message> fetchRecentInboxMessages(int maxMessages) throws Exception {
        return fetchRecentInbox(maxMessages, (done, total) -> {
        }).messages();
    }

    /**
     * Fetches up to {@code maxMessages} of the newest inbox messages in full.
     *
     * <p>Messages are downloaded {@value #BATCH_SIZE} at a time in a single HTTP
     * request each, instead of one request per message, which is what made
     * scanning 100 messages take about a minute.</p>
     *
     * @param progress called as messages arrive with (downloaded, total)
     */
    public FetchResult fetchRecentInbox(int maxMessages, BiConsumer<Integer, Integer> progress)
            throws Exception {
        Gmail gmailClient = ensureGmail();

        List<String> ids = collectIds(maxMessages, (pageToken, pageSize) -> {
            ListMessagesResponse response = gmailClient.users()
                    .messages()
                    .list("me")
                    .setLabelIds(Collections.singletonList("INBOX"))
                    .setMaxResults((long) pageSize)
                    .setPageToken(pageToken)
                    .execute();

            List<String> pageIds = new ArrayList<>();

            if (response.getMessages() != null) {
                for (Message message : response.getMessages()) {
                    pageIds.add(message.getId());
                }
            }

            return new Page(pageIds, response.getNextPageToken());
        });

        synchronized (cache) {
            return fetchAll(ids, cache, chunk -> fetchBatch(gmailClient, chunk), Thread::sleep, progress);
        }
    }

    /** Downloads one batch. Ids missing from the result failed and should be retried. */
    private static Map<String, Message> fetchBatch(Gmail gmailClient, List<String> ids) throws IOException {
        Map<String, Message> fetched = new HashMap<>();
        BatchRequest batch = gmailClient.batch();

        for (String id : ids) {
            gmailClient.users()
                    .messages()
                    .get("me", id)
                    .setFormat("full")
                    .queue(batch, new JsonBatchCallback<Message>() {
                        @Override
                        public void onSuccess(Message message, HttpHeaders headers) {
                            fetched.put(id, message);
                        }

                        @Override
                        public void onFailure(GoogleJsonError error, HttpHeaders headers) {
                            // Usually 429 "too many concurrent requests". Left out of
                            // the result so fetchAll retries it after a pause.
                        }
                    });
        }

        batch.execute();
        return fetched;
    }

    /** One page of message ids from messages.list, plus the token for the next page. */
    record Page(List<String> ids, String nextPageToken) {
    }

    @FunctionalInterface
    interface PageFetcher {
        Page fetch(String pageToken, int pageSize) throws IOException;
    }

    /** Downloads a group of messages; ids missing from the returned map failed. */
    @FunctionalInterface
    interface BatchFetcher {
        Map<String, Message> fetch(List<String> ids) throws IOException;
    }

    @FunctionalInterface
    interface Sleeper {
        void sleep(long millis) throws InterruptedException;
    }

    /**
     * Follows nextPageToken until {@code maxMessages} ids are collected or the
     * inbox runs out. A single messages.list call returns at most 500 ids, so
     * asking for 1000 without paging silently returned only 500.
     */
    static List<String> collectIds(int maxMessages, PageFetcher fetcher) throws IOException {
        List<String> ids = new ArrayList<>();
        String pageToken = null;

        while (ids.size() < maxMessages) {
            int pageSize = Math.min(MAX_PAGE_SIZE, maxMessages - ids.size());
            Page page = fetcher.fetch(pageToken, pageSize);

            for (String id : page.ids()) {
                if (ids.size() < maxMessages) {
                    ids.add(id);
                }
            }

            pageToken = page.nextPageToken();

            if (pageToken == null || pageToken.isEmpty() || page.ids().isEmpty()) {
                break;
            }
        }

        return ids;
    }

    /**
     * Returns the messages for {@code ids}, in the same order, using the cache
     * where possible and downloading the rest in batches of {@value #BATCH_SIZE}.
     *
     * <p>Gmail often rejects some requests in a batch with "rate limit exceeded".
     * Those are retried with growing pauses (1s, 2s, 4s). Messages that still
     * fail are reported in {@link FetchResult#failedIds()} rather than failing
     * the whole scan.</p>
     */
    static FetchResult fetchAll(List<String> ids, Map<String, Message> cache, BatchFetcher fetcher,
                                Sleeper sleeper, BiConsumer<Integer, Integer> progress)
            throws IOException, InterruptedException {
        List<String> pending = new ArrayList<>();

        for (String id : ids) {
            if (!cache.containsKey(id)) {
                pending.add(id);
            }
        }

        int total = ids.size();
        int done = total - pending.size();
        progress.accept(done, total);

        IOException lastError = null;

        for (int attempt = 0; attempt < MAX_ATTEMPTS && !pending.isEmpty(); attempt++) {
            if (attempt > 0) {
                sleeper.sleep(1000L << (attempt - 1));
            }

            List<String> failed = new ArrayList<>();

            for (int start = 0; start < pending.size(); start += BATCH_SIZE) {
                List<String> chunk = pending.subList(start, Math.min(start + BATCH_SIZE, pending.size()));
                Map<String, Message> fetched;

                try {
                    fetched = fetcher.fetch(chunk);
                } catch (IOException e) {
                    // The whole request failed (e.g. a network blip). Retry the chunk.
                    lastError = e;
                    fetched = Map.of();
                }

                for (String id : chunk) {
                    Message message = fetched.get(id);

                    if (message != null) {
                        cache.put(id, message);
                        done++;
                    } else {
                        failed.add(id);
                    }
                }

                progress.accept(done, total);
            }

            pending = failed;
        }

        List<Message> messages = new ArrayList<>();

        for (String id : ids) {
            Message message = cache.get(id);

            if (message != null) {
                messages.add(message);
            }
        }

        if (messages.isEmpty() && lastError != null) {
            // Nothing could be downloaded at all; report the real problem.
            throw lastError;
        }

        return new FetchResult(messages, List.copyOf(pending));
    }

    // ---- Signing in and out --------------------------------------------------

    private static Path home() {
        return Path.of(System.getProperty("user.home"));
    }

    /**
     * Chooses whether the next sign-in is saved on this computer ("Keep me
     * signed in"). Takes effect at the next sign-in.
     */
    public void setRememberMe(boolean remember) {
        synchronized (gmailLock) {
            this.rememberMe = remember;
        }
    }

    /** True while signed in to Gmail. */
    public boolean isSignedIn() {
        synchronized (gmailLock) {
            return gmail != null;
        }
    }

    /** True if the current or next sign-in is saved on this computer. */
    public boolean isRemembered() {
        synchronized (gmailLock) {
            return rememberMe;
        }
    }

    /**
     * True if the user chose "Keep me signed in" before, so the app can scan
     * without asking. Also turns remembering on for this session.
     */
    public boolean hasSavedSignIn() {
        boolean saved = SavedSignIn.exists(home());

        if (saved) {
            setRememberMe(true);
        }

        return saved;
    }

    /** Removes a session saved automatically by older versions. True if one was removed. */
    public static boolean removeLegacySignIn() {
        return SavedSignIn.removeLegacy(home());
    }

    /** The signed-in Gmail address, or null if unknown. */
    public String accountEmail() {
        synchronized (gmailLock) {
            return accountEmail;
        }
    }

    /**
     * Signs out: asks Google to cancel the session, deletes any saved
     * session from this computer, and forgets downloaded messages.
     */
    public void signOut() {
        Credential toRevoke;

        synchronized (gmailLock) {
            toRevoke = credential;
            gmail = null;
            credential = null;
            accountEmail = null;
            rememberMe = false;
        }

        synchronized (cache) {
            cache.clear();
        }

        SavedSignIn.forget(home());

        if (toRevoke != null) {
            String token = toRevoke.getRefreshToken() != null ? toRevoke.getRefreshToken() : toRevoke.getAccessToken();
            SavedSignIn.revoke(token);
        }
    }

    /**
     * Called when the app closes. A session the user didn't ask to keep is
     * cancelled with Google, so it can't be used after the app is gone.
     */
    public void endSessionIfNotRemembered() {
        boolean remembered;

        synchronized (gmailLock) {
            remembered = rememberMe;
        }

        if (!remembered && isSignedIn()) {
            signOut();
        }
    }

    private Gmail ensureGmail() throws Exception {
        synchronized (gmailLock) {
            if (gmail != null) {
                return gmail;
            }

            // The client secret lives outside the project, never on the classpath,
            // so it can't end up in git or inside a jar or .app you share.
            Path secretsFile = ClientSecretsLocator.locate(System.getenv(), home());
            ClientSecretsLocator.restrictToOwner(secretsFile);

            GoogleClientSecrets clientSecrets;

            try (Reader reader = Files.newBufferedReader(secretsFile, StandardCharsets.UTF_8)) {
                clientSecrets = GoogleClientSecrets.load(JSON_FACTORY, reader);
            }

            var httpTransport = GoogleNetHttpTransport.newTrustedTransport();

            GoogleAuthorizationCodeFlow flow = new GoogleAuthorizationCodeFlow.Builder(
                    httpTransport,
                    JSON_FACTORY,
                    clientSecrets,
                    SCOPES
            )
                    .setDataStoreFactory(sessionStore(rememberMe))
                    .setAccessType("offline")
                    .build();

            // The sign-in redirect is only accepted on this computer (localhost).
            LocalServerReceiver receiver =
                    new LocalServerReceiver.Builder().setHost("localhost").setPort(8888).build();

            credential = new ChooseAccountInstalledApp(flow, receiver).authorize("user");

            gmail = new Gmail.Builder(httpTransport, JSON_FACTORY, credential)
                    .setApplicationName(APPLICATION_NAME)
                    .build();

            try {
                accountEmail = gmail.users().getProfile("me").execute().getEmailAddress();
            } catch (IOException e) {
                accountEmail = null;
            }

            return gmail;
        }
    }

    /**
     * Where the session is kept. Memory unless the user chose "Keep me signed
     * in": then a folder in ~/.csusm-filter that only their account can read
     * (the client library creates it owner-only).
     */
    static DataStoreFactory sessionStore(boolean remember) throws IOException {
        if (!remember) {
            return new MemoryDataStoreFactory();
        }

        Files.createDirectories(SavedSignIn.directory(home()));
        return new FileDataStoreFactory(SavedSignIn.directory(home()).toFile());
    }

    /**
     * Opens Google's sign-in page with the account chooser, so the user always
     * sees and confirms which account they're signing in with, even if their
     * browser is already signed in to Google.
     */
    private static final class ChooseAccountInstalledApp extends AuthorizationCodeInstalledApp {
        ChooseAccountInstalledApp(GoogleAuthorizationCodeFlow flow, LocalServerReceiver receiver) {
            super(flow, receiver);
        }

        @Override
        protected void onAuthorization(AuthorizationCodeRequestUrl authorizationUrl) throws IOException {
            authorizationUrl.set("prompt", "select_account");
            super.onAuthorization(authorizationUrl);
        }
    }
}
