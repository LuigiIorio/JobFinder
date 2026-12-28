package io.github.luigiiorio.jobfinder.login;

import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import io.github.luigiiorio.jobfinder.savedjob.SavedJobStatus;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;

/**
 * The job that a visitor marked before the login, in one place or in all: it waits in the session, a few minutes at most, until they are logged in.
 *
 * @param returnTo the page to open after it: always one of ours, never an address that comes from outside
 */
public record PendingMark(List<Long> postingIds, SavedJobStatus status, String title, String returnTo) {

    private static final String[] NAMES = {"pendingPosting", "pendingStatus", "pendingTitle", "pendingReturnTo"};

    /** As simple texts, so a session written before an update of the app can still be read. */
    public void keep(HttpServletRequest request) {
        HttpSession session = request.getSession();
        String[] values = {postingIds.stream().map(Object::toString).collect(Collectors.joining(",")), status.name(), title, returnTo};
        for (int i = 0; i < NAMES.length; i++) {
            session.setAttribute(NAMES[i], values[i]);
        }
    }

    /** @return null if there is nothing waiting */
    static PendingMark of(HttpServletRequest request) {
        HttpSession session = request.getSession(false);
        if (session == null || !(session.getAttribute(NAMES[0]) instanceof String postingIds)) {
            return null;
        }
        return new PendingMark(Stream.of(postingIds.split(",")).map(Long::valueOf).toList(), SavedJobStatus.valueOf((String) session.getAttribute(NAMES[1])),
                (String) session.getAttribute(NAMES[2]), (String) session.getAttribute(NAMES[3]));
    }

    static void forget(HttpServletRequest request) {
        for (String name : NAMES) {
            request.getSession().removeAttribute(name);
        }
    }
}
