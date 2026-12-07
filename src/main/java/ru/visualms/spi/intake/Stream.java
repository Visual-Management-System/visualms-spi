package ru.visualms.spi.intake;

import java.util.Objects;
import java.util.regex.Pattern;

/**
 * A stream of raw records the plugin reads, with its own schedule: payments every hour, leases once a day. The
 * administrator may change the schedule per instance. Since 1.5
 *
 * @param code       stable within the plugin, {@code [a-z][a-z0-9-]*}: {@code payments}, {@code acts}
 * @param schedule   the default schedule, a cron expression of six fields ({@code 0 0 3 * * *}); null — by the button
 *                   only
 * @param periodDays how many days back a scheduled run reads ({@link RunContext#period()}); 0 — the stream is not
 *                   bound to dates (a dictionary), the run gets an empty period
 * @param keepRaw    keep the raw records; false — translate and drop them (high-volume streams)
 */
public record Stream(String code, String title, String schedule, int periodDays, boolean keepRaw) {

    private static final Pattern CODE = Pattern.compile("[a-z][a-z0-9-]*");

    public Stream {
        Objects.requireNonNull(code, "code");
        Objects.requireNonNull(title, "title");
        if (!CODE.matcher(code).matches()) {
            throw new IllegalArgumentException("stream code «" + code + "» is not [a-z][a-z0-9-]*");
        }
        if (periodDays < 0) {
            throw new IllegalArgumentException("periodDays is not negative");
        }
    }

    /** A dated stream read by a schedule, its raw records kept. */
    public static Stream of(String code, String title, String schedule, int periodDays) {
        return new Stream(code, title, schedule, periodDays, true);
    }
}
