package io.github.luigiiorio.jobfinder.lock;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Optional;
import java.util.function.Supplier;

import javax.sql.DataSource;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.CannotGetJdbcConnectionException;
import org.springframework.stereotype.Component;

/**
 * Locks that hold for all the copies of the app, because they live in the database they share.
 * A lock belongs to one connection, kept open while the work runs: if the copy dies, the connection closes
 * and PostgreSQL frees the lock on its own.
 */
@Component
public class DatabaseLock {

    private static final Logger log = LoggerFactory.getLogger(DatabaseLock.class);

    /** What can be locked. The number is what PostgreSQL sees: never change it, an old copy may still be running. */
    public enum Name {
        /** Who changes the postings: a sync, or the analysis of one posting. */
        POSTINGS(1),
        /** Who spends money: an analysis round or a comparison of the models. */
        PAID_ROUND(2);

        private final int key;

        Name(int key) {
            this.key = key;
        }
    }

    private final DataSource dataSource;

    public DatabaseLock(DataSource dataSource) {
        this.dataSource = dataSource;
    }

    /** Waits for its turn: first come, first served. Not to be called again from inside the work: it would wait forever. */
    public <T> T run(Name name, Supplier<T> work) {
        try (Connection connection = dataSource.getConnection()) {
            call(connection, "SELECT pg_advisory_lock(?)", name);
            return runAndUnlock(connection, name, work);
        } catch (SQLException e) {
            throw new CannotGetJdbcConnectionException("Lock " + name + " not available", e);
        }
    }

    /** Does not wait: empty if somebody else has the lock. */
    public <T> Optional<T> tryRun(Name name, Supplier<T> work) {
        try (Connection connection = dataSource.getConnection()) {
            if (!call(connection, "SELECT pg_try_advisory_lock(?)", name)) {
                return Optional.empty();
            }
            return Optional.of(runAndUnlock(connection, name, work));
        } catch (SQLException e) {
            throw new CannotGetJdbcConnectionException("Lock " + name + " not available", e);
        }
    }

    private <T> T runAndUnlock(Connection connection, Name name, Supplier<T> work) {
        try {
            return work.get();
        } finally {
            unlock(connection, name);
        }
    }

    /** The work is done, so a problem here must not hide its result. */
    private void unlock(Connection connection, Name name) {
        try {
            if (!call(connection, "SELECT pg_advisory_unlock(?)", name)) {
                log.warn("Lock {}: it was lost while the work was running", name);
            }
        } catch (SQLException e) {
            // The connection broke, so PostgreSQL has already freed the lock. It must not go back to the pool
            log.warn("Lock {}: the connection broke while the work was running", name, e);
            try {
                connection.abort(Runnable::run);
            } catch (SQLException ignored) {
                // already closed
            }
        }
    }

    /** False only if PostgreSQL answers "no". Waiting for a lock has no answer, so it is always true. */
    private static boolean call(Connection connection, String sql, Name name) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setLong(1, name.key);
            try (ResultSet result = statement.executeQuery()) {
                result.next();
                return !"f".equals(result.getString(1));
            }
        }
    }
}
