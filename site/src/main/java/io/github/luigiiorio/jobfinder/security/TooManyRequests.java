package io.github.luigiiorio.jobfinder.security;

import java.io.IOException;
import java.net.InetAddress;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpFilter;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.web.util.UrlPathHelper;

/**
 * One computer cannot keep the site busy for everybody. Each address has a store of requests: every request takes one, and they come
 * back a few every second. When the store is empty the answer is "try again soon", without a session, a page or the database: this is
 * the first thing that sees a request. A refused request takes nothing, so who slows down is served again at once.
 * The addresses stay only in memory, and only until their store is full again. Each copy of the site counts its own.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
class TooManyRequests extends HttpFilter {

    private static final Logger log = LoggerFactory.getLogger(TooManyRequests.class);

    /** An attack from very many computers must not fill the memory: over this, the new ones are not counted. */
    static final int MOST_ADDRESSES = 50_000;
    /** The long answers count more, or one computer could make AWS send a lot of data, and that costs money. No page of the site needs them. */
    private static final Set<String> LONG_ANSWERS = Set.of("/jobs", "/preview.png");
    static final int LONG = 20;
    private static final Duration BETWEEN_WARNINGS = Duration.ofMinutes(1);
    private static final byte[] ANSWER = "Too many requests from your connection. Please try again in a few seconds.\n".getBytes(StandardCharsets.UTF_8);

    private final int atOnce;
    private final int perSecond;
    private final transient Clock clock;
    private final transient Map<String, Store> stores = new HashMap<>();
    private transient Instant lastWarning = Instant.EPOCH;

    @Autowired
    TooManyRequests(@Value("${jobfinder.requests.at-once}") int atOnce, @Value("${jobfinder.requests.per-second}") int perSecond) {
        this(atOnce, perSecond, Clock.systemUTC());
    }

    TooManyRequests(int atOnce, int perSecond, Clock clock) {
        this.atOnce = atOnce;
        this.perSecond = perSecond;
        this.clock = clock;
    }

    private record Store(double left, Instant at) {
    }

    @Override
    protected void doFilter(HttpServletRequest request, HttpServletResponse response, FilterChain chain) throws IOException, ServletException {
        if (isCheckOfAws(request) || allows(request.getRemoteAddr(), weight(request))) {
            chain.doFilter(request, response);
            return;
        }
        response.setStatus(HttpStatus.TOO_MANY_REQUESTS.value());
        response.setHeader("Retry-After", "10");
        response.setHeader("Cache-Control", "no-store");
        response.setContentType("text/plain;charset=UTF-8");
        response.setContentLength(ANSWER.length);
        response.getOutputStream().write(ANSWER);
    }

    /**
     * AWS asks from inside its network if the site is alive: without an answer it would turn it off. A visitor always has a public
     * address here, also if they write another one in the headers, because the load balancer adds the real one.
     */
    private static boolean isCheckOfAws(HttpServletRequest request) {
        return request.getRequestURI().startsWith("/actuator/health/") && InetAddress.ofLiteral(request.getRemoteAddr()).isSiteLocalAddress();
    }

    private static int weight(HttpServletRequest request) {
        String path = UrlPathHelper.defaultInstance.getPathWithinApplication(request);
        return LONG_ANSWERS.contains(path) || path.startsWith("/swagger-ui/") ? LONG : 1;
    }

    private synchronized boolean allows(String address, int weight) {
        Instant now = clock.instant();
        Store store = stores.get(address);
        if (store == null && stores.size() >= MOST_ADDRESSES) {
            return true;
        }
        double left = store == null ? atOnce : leftNow(store, now);
        if (left < weight) {
            stores.put(address, new Store(left, now));
            warn(now);
            return false;
        }
        stores.put(address, new Store(left - weight, now));
        return true;
    }

    private double leftNow(Store store, Instant now) {
        double back = Math.max(0, Duration.between(store.at(), now).toMillis()) / 1000.0 * perSecond;
        return Math.min(atOnce, store.left() + back);
    }

    /** Without the address: the log is kept, and an address says who somebody is. */
    private void warn(Instant now) {
        if (now.isAfter(lastWarning.plus(BETWEEN_WARNINGS))) {
            lastWarning = now;
            log.warn("A computer asks for too many pages: until it slows down it gets 429");
        }
    }

    /** Also when nobody comes: the privacy page says that an address is kept for a few minutes. */
    @Scheduled(fixedDelay = 60_000)
    synchronized void forgetTheFullOnes() {
        Instant now = clock.instant();
        stores.values().removeIf(store -> leftNow(store, now) >= atOnce);
    }

    synchronized int addresses() {
        return stores.size();
    }
}
