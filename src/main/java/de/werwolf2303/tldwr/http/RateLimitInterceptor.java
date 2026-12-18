package de.werwolf2303.tldwr.http;

import com.squareup.okhttp.Interceptor;
import com.squareup.okhttp.Response;
import de.werwolf2303.tldwr.PublicValues;

import java.io.IOException;
import java.io.InterruptedIOException;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Logger;

/**
 * Retries requests answered with 429 (Too Many Requests) after the time given in the Retry-After header
 */
public class RateLimitInterceptor implements Interceptor {
    private static final int MAX_RETRIES = 3;
    private static final long MAX_WAIT_MILLIS = 120_000;
    // Used when the server sends no usable Retry-After header
    private static final long[] DEFAULT_WAIT_MILLIS = {5_000, 15_000, 30_000};

    private final Logger logger = PublicValues.newLogger(RateLimitInterceptor.class.getSimpleName());
    // Shared by all requests, so that others don't keep hitting a host that asked us to wait
    private final Map<String, Long> blockedUntil = new ConcurrentHashMap<>();
    private final Waiter waiter;

    public RateLimitInterceptor() {
        this(new SwingWaiter());
    }

    RateLimitInterceptor(Waiter waiter) {
        this.waiter = waiter;
    }

    interface Waiter {
        void await(long millis) throws InterruptedIOException;
    }

    @Override
    public Response intercept(Chain chain) throws IOException {
        String host = chain.request().httpUrl().host();

        for (int attempt = 0; ; attempt++) {
            long remaining = blockedUntil.getOrDefault(host, 0L) - System.currentTimeMillis();
            if (remaining > 0) waiter.await(remaining);

            Response response = chain.proceed(chain.request());
            if (response.code() != 429) return response;

            long wait = parseRetryAfter(response.header("Retry-After"), System.currentTimeMillis());
            if (wait < 0) wait = DEFAULT_WAIT_MILLIS[Math.min(attempt, DEFAULT_WAIT_MILLIS.length - 1)];
            response.body().close();

            if (attempt >= MAX_RETRIES || wait > MAX_WAIT_MILLIS) {
                throw new IOException("Rate limited by " + host + " (HTTP 429). Please try again in "
                        + Math.max(1, (wait + 999) / 1000) + " seconds");
            }

            logger.warning("Rate limited by " + host + ". Retrying in " + wait + " ms");
            blockedUntil.put(host, System.currentTimeMillis() + wait);
        }
    }

    /**
     * @param value Retry-After header, either in seconds or as a HTTP date
     * @return Milliseconds to wait, or -1 if the header is missing or invalid
     */
    static long parseRetryAfter(String value, long now) {
        if (value == null) return -1;
        value = value.trim();

        if (value.matches("\\d{1,9}")) return Long.parseLong(value) * 1000;

        try {
            long date = ZonedDateTime.parse(value, DateTimeFormatter.RFC_1123_DATE_TIME).toInstant().toEpochMilli();
            return Math.max(0, date - now);
        } catch (DateTimeParseException e) {
            return -1;
        }
    }
}
