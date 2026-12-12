package edu.csusm.mailfilter.service;

import edu.csusm.mailfilter.util.Domains;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Scores the classic student-targeted scam: a shouting, too-good-to-be-true
 * offer (a job, prize or money), often from a personal Gmail account, often
 * with nothing in the body but a subject line or a phone number.
 *
 * <p>No single sign is enough. Each adds points, and a message is flagged
 * when the total reaches the threshold <em>and</em> at least one sign is
 * about the content itself. A friend's empty "lunch?" email from Gmail is
 * not a scam; "PAID ASSISTANT POSITION $500 WEEKLY" from Gmail with no body is.</p>
 */
public final class ScamChecks {

    /** Points needed for ordinary mail. */
    static final int THRESHOLD = 3;

    /**
     * Points needed for bulk mail. Real promotions shout and run giveaways,
     * so they need much stronger evidence before moving from Spam to Unsafe.
     */
    static final int BULK_THRESHOLD = 5;

    /** Phrases that promise easy money, prizes or jobs, or push for a fast reply. */
    static final List<String> BAIT_PHRASES = List.of(
            // Fake jobs
            "part-time job", "part time job", "job offer", "job opportunity", "remote job", "remote position",
            "work from home", "work-from-home", "personal assistant", "flexible hours", "weekly pay",
            "paid weekly", "hiring immediately", "no experience needed", "no experience required",
            "earn up to", "make money", "easy money", "extra income",
            // Prizes
            "you have won", "you've won", "claim your prize", "claim your reward",
            "free gift", "gift card", "lottery", "sweepstakes", "free iphone", "free laptop", "free macbook",
            // Money transfers and investments
            "cash app", "cashapp", "zelle", "venmo", "western union", "wire transfer", "bitcoin", "crypto",
            "investment opportunity", "guaranteed income", "risk-free", "risk free", "100% free",
            "double your money", "student loan forgiveness", "unclaimed funds",
            // Pressure
            "act now", "urgent response", "respond immediately", "reply asap", "limited slots",
            "only a few spots", "kindly reply", "kindly respond", "kindly send", "text me at"
    );

    /**
     * The phrases as whole-word patterns, so "crypto" doesn't match
     * "cryptography" in a CS course email.
     */
    private static final List<Pattern> BAIT_PATTERNS = BAIT_PHRASES.stream()
            .map(p -> Pattern.compile("(?<![\\w])" + Pattern.quote(p) + "(?![\\w])"))
            .toList();

    private static final Pattern MONEY = Pattern.compile(
            "\\$\\s?\\d{1,3}(,\\d{3})+|\\$\\s?\\d{3,}|\\b\\d{3,}\\s?(usd|dollars)\\b", Pattern.CASE_INSENSITIVE);

    private static final Pattern SHOUTING_PUNCTUATION = Pattern.compile("!{2,}|\\${2,}|\\?{3,}");

    private ScamChecks() {
    }

    /** Signs found, and whether together they are enough to flag the message. */
    public record Result(boolean scam, int score, List<String> reasons) {
    }

    /**
     * @param subject      the Subject header
     * @param bodyText     the visible text of the body (HTML already stripped)
     * @param senderDomain domain of the From address
     * @param bulk         whether {@link BulkMailDetector} found this to be bulk mail
     */
    public static Result check(String subject, String bodyText, String senderDomain, boolean bulk) {
        String safeSubject = subject == null ? "" : subject;
        String body = bodyText == null ? "" : bodyText.strip();
        String everything = (safeSubject + " \n " + body).toLowerCase(Locale.ROOT);

        int score = 0;
        boolean contentSign = false;
        List<String> reasons = new ArrayList<>();

        if (isShouting(safeSubject)) {
            score += 1;
            contentSign = true;
            reasons.add("Subject is written in ALL CAPS");
        }

        if (SHOUTING_PUNCTUATION.matcher(safeSubject).find()) {
            score += 1;
            reasons.add("Subject uses excessive punctuation");
        }

        List<String> bait = new ArrayList<>();

        for (int i = 0; i < BAIT_PHRASES.size(); i++) {
            if (BAIT_PATTERNS.get(i).matcher(everything).find()) {
                bait.add(BAIT_PHRASES.get(i));
            }
        }

        if (!bait.isEmpty()) {
            score += 2;
            contentSign = true;
            reasons.add("Too-good-to-be-true wording: \"" + String.join("\", \"", bait.subList(0, Math.min(3, bait.size()))) + "\"");
        }

        Matcher money = MONEY.matcher(everything);

        if (money.find()) {
            score += 1;
            contentSign = true;
            reasons.add("Promises money (" + money.group().trim() + ")");
        }

        if (Domains.isFreemail(senderDomain)) {
            score += 1;
            reasons.add("Sent from a personal email account (@" + senderDomain + ")");
        }

        if (body.isEmpty()) {
            score += 2;
            reasons.add("Email has no body text, only a subject");
        }

        boolean scam = contentSign && score >= (bulk ? BULK_THRESHOLD : THRESHOLD);

        return new Result(scam, score, scam ? reasons : List.of());
    }

    /** True when most of the subject's letters are capitals, ignoring short subjects like "FYI". */
    static boolean isShouting(String subject) {
        int letters = 0;
        int upper = 0;

        for (int i = 0; i < subject.length(); i++) {
            char c = subject.charAt(i);

            if (Character.isLetter(c)) {
                letters++;

                if (Character.isUpperCase(c)) {
                    upper++;
                }
            }
        }

        return letters >= 8 && upper >= letters * 0.7;
    }
}
