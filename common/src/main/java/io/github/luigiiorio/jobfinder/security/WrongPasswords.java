package io.github.luigiiorio.jobfinder.security;

import java.io.IOException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpFilter;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * After 10 wrong passwords a computer has to wait up to 15 minutes. The password is too long to be guessed, but every check is slow
 * on purpose: many together would keep the service busy, and the visitors would wait. Only for that computer, so nobody can lock
 * me out. The addresses stay only in memory, and each copy of a service counts its own.
 */
public class WrongPasswords extends HttpFilter {

    static final int MOST = 10;
    static final Duration WAIT = Duration.ofMinutes(15);
    private static final int TOO_MANY_REQUESTS = 429;

    private final transient Clock clock;
    private final transient Map<String, Attempts> attempts = new HashMap<>();

    public WrongPasswords() {
        this(Clock.systemUTC());
    }

    WrongPasswords(Clock clock) {
        this.clock = clock;
    }

    private record Attempts(Instant first, int count) {
    }

    @Override
    protected void doFilter(HttpServletRequest request, HttpServletResponse response, FilterChain chain) throws IOException, ServletException {
        if (request.getHeader("Authorization") == null) {
            chain.doFilter(request, response);
            return;
        }
        String address = request.getRemoteAddr();
        // Counted before the check, or many requests at the same moment would all pass
        if (!allows(address)) {
            response.setHeader("Retry-After", String.valueOf(WAIT.toSeconds()));
            response.setStatus(TOO_MANY_REQUESTS);
            return;
        }
        chain.doFilter(request, response);
        if (response.getStatus() != HttpServletResponse.SC_UNAUTHORIZED) {
            forget(address);
        }
    }

    private synchronized boolean allows(String address) {
        Instant now = clock.instant();
        attempts.values().removeIf(old -> !old.first().plus(WAIT).isAfter(now));
        Attempts before = attempts.getOrDefault(address, new Attempts(now, 0));
        if (before.count() >= MOST) {
            return false;
        }
        attempts.put(address, new Attempts(before.first(), before.count() + 1));
        return true;
    }

    private synchronized void forget(String address) {
        attempts.remove(address);
    }
}
