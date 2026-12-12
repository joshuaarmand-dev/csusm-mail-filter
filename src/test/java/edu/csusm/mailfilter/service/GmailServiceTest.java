package edu.csusm.mailfilter.service;

import com.google.api.services.gmail.model.Message;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GmailServiceTest {

    @Test
    void followsPageTokensPast500() throws IOException {
        FakeInbox inbox = new FakeInbox(1200);

        List<String> ids = GmailService.collectIds(1000, inbox);

        assertEquals(1000, ids.size());
        assertEquals("m0", ids.get(0));
        assertEquals("m999", ids.get(999));
        assertEquals(List.of(500, 500), inbox.requestedPageSizes);
    }

    @Test
    void lastPageAsksOnlyForWhatIsLeft() throws IOException {
        FakeInbox inbox = new FakeInbox(1200);

        GmailService.collectIds(600, inbox);

        assertEquals(List.of(500, 100), inbox.requestedPageSizes);
    }

    @Test
    void stopsWhenInboxRunsOut() throws IOException {
        FakeInbox inbox = new FakeInbox(30);

        List<String> ids = GmailService.collectIds(100, inbox);

        assertEquals(30, ids.size());
        assertEquals(1, inbox.requestedPageSizes.size());
    }

    @Test
    void emptyInboxGivesNoIds() throws IOException {
        assertEquals(List.of(), GmailService.collectIds(100, new FakeInbox(0)));
    }

    /** Pretends to be messages.list over an inbox of n messages. */
    private static final class FakeInbox implements GmailService.PageFetcher {
        private final int size;
        final List<Integer> requestedPageSizes = new ArrayList<>();

        FakeInbox(int size) {
            this.size = size;
        }

        @Override
        public GmailService.Page fetch(String pageToken, int pageSize) {
            requestedPageSizes.add(pageSize);

            int start = (pageToken == null) ? 0 : Integer.parseInt(pageToken);
            int end = Math.min(size, start + Math.min(pageSize, GmailService.MAX_PAGE_SIZE));

            List<String> ids = new ArrayList<>();

            for (int i = start; i < end; i++) {
                ids.add("m" + i);
            }

            String next = (end < size) ? String.valueOf(end) : null;
            return new GmailService.Page(ids, next);
        }
    }

    // ---- fetchAll: batching, caching, retries -----------------------------

    @Test
    void downloadsInBatchesOf50() throws Exception {
        FakeGmail gmail = new FakeGmail();

        GmailService.FetchResult result = fetch(ids(120), new HashMap<>(), gmail);

        assertEquals(List.of(50, 50, 20), gmail.batchSizes);
        assertEquals(120, result.messages().size());
        assertTrue(result.failedIds().isEmpty());
    }

    @Test
    void keepsNewestFirstOrder() throws Exception {
        GmailService.FetchResult result = fetch(ids(5), new HashMap<>(), new FakeGmail());

        List<String> order = new ArrayList<>();
        result.messages().forEach(m -> order.add(m.getId()));

        assertEquals(ids(5), order);
    }

    @Test
    void cachedMessagesAreNotDownloadedAgain() throws Exception {
        Map<String, Message> cache = new LinkedHashMap<>();
        FakeGmail gmail = new FakeGmail();

        fetch(ids(100), cache, gmail);
        gmail.batchSizes.clear();

        // A second scan where two new messages arrived on top.
        List<String> secondScan = new ArrayList<>(List.of("new1", "new2"));
        secondScan.addAll(ids(98));

        GmailService.FetchResult result = fetch(secondScan, cache, gmail);

        assertEquals(List.of(2), gmail.batchSizes, "only the 2 new messages should be downloaded");
        assertEquals(100, result.messages().size());
    }

    @Test
    void rateLimitedMessagesAreRetriedWithBackoff() throws Exception {
        FakeGmail gmail = new FakeGmail();
        gmail.failFirstAttempt.addAll(List.of("m3", "m7"));
        List<Long> sleeps = new ArrayList<>();

        GmailService.FetchResult result = GmailService.fetchAll(
                ids(10), new HashMap<>(), gmail, sleeps::add, (d, t) -> { });

        assertEquals(10, result.messages().size());
        assertTrue(result.failedIds().isEmpty());
        assertEquals(List.of(10, 2), gmail.batchSizes, "only the 2 failures are retried");
        assertEquals(List.of(1000L), sleeps);
    }

    @Test
    void messagesThatKeepFailingAreReportedNotFatal() throws Exception {
        FakeGmail gmail = new FakeGmail();
        gmail.alwaysFail.add("m4");
        List<Long> sleeps = new ArrayList<>();

        GmailService.FetchResult result = GmailService.fetchAll(
                ids(10), new HashMap<>(), gmail, sleeps::add, (d, t) -> { });

        assertEquals(9, result.messages().size());
        assertEquals(List.of("m4"), result.failedIds());
        assertEquals(List.of(1000L, 2000L, 4000L), sleeps);
        assertEquals(GmailService.MAX_ATTEMPTS, gmail.batchSizes.size());
    }

    @Test
    void networkFailureOnEveryAttemptIsThrown() {
        GmailService.BatchFetcher broken = chunk -> {
            throw new IOException("network down");
        };

        boolean threw = false;

        try {
            GmailService.fetchAll(ids(5), new HashMap<>(), broken, ms -> { }, (d, t) -> { });
        } catch (IOException e) {
            threw = e.getMessage().equals("network down");
        } catch (InterruptedException e) {
            throw new AssertionError(e);
        }

        assertTrue(threw, "if nothing could be downloaded, the real error should be shown");
    }

    @Test
    void progressReachesTotal() throws Exception {
        List<Integer> reported = new ArrayList<>();

        GmailService.fetchAll(ids(120), new HashMap<>(), new FakeGmail(), ms -> { },
                (done, total) -> reported.add(done));

        assertEquals(List.of(0, 50, 100, 120), reported);
    }

    private static GmailService.FetchResult fetch(List<String> ids, Map<String, Message> cache,
                                                  FakeGmail gmail) throws Exception {
        return GmailService.fetchAll(ids, cache, gmail, ms -> { }, (d, t) -> { });
    }

    private static List<String> ids(int n) {
        List<String> ids = new ArrayList<>();

        for (int i = 0; i < n; i++) {
            ids.add("m" + i);
        }

        return ids;
    }

    /** Pretends to be a Gmail batch endpoint that can reject some requests. */
    private static final class FakeGmail implements GmailService.BatchFetcher {
        final List<Integer> batchSizes = new ArrayList<>();
        final Set<String> failFirstAttempt = new HashSet<>();
        final Set<String> alwaysFail = new HashSet<>();

        @Override
        public Map<String, Message> fetch(List<String> ids) {
            batchSizes.add(ids.size());
            Map<String, Message> result = new HashMap<>();

            for (String id : ids) {
                if (alwaysFail.contains(id) || failFirstAttempt.remove(id)) {
                    continue;
                }

                result.put(id, new Message().setId(id));
            }

            return result;
        }
    }
}
