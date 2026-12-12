package edu.csusm.mailfilter.model;

import java.util.List;

public class Msg {
    public final String id;
    public final String subject;
    public final String from;
    public final String received;
    public final String webLink;

    /** The sender's display name, e.g. "Canvas" in {@code Canvas <notifications@instructure.com>}. */
    public String fromName = "";

    /** The first line or so of the body, for the preview under the subject. */
    public String snippet = "";

    /** Gmail's internal timestamp in milliseconds, for sorting. 0 if unknown. */
    public long receivedMillis;

    public List<String> reasons = List.of();
    public Category category = Category.UNFILTERED;

    /** Sender authentication result, e.g. "DMARC pass (csusm.edu)". */
    public String auth = "";

    /** Web links found in the message, as checked by LinkScanner. */
    public List<String> links = List.of();

    /** File names of the message's attachments. */
    public List<String> attachments = List.of();

    public Msg(String id, String subject, String from, String received, String webLink) {
        this.id = id;
        this.subject = subject;
        this.from = from;
        this.received = received;
        this.webLink = webLink;
    }

    /** Display name if there is one, otherwise the address. */
    public String senderLabel() {
        return (fromName == null || fromName.isBlank()) ? from : fromName;
    }
}
