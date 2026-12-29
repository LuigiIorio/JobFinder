package io.github.luigiiorio.jobfinder;

import com.zaxxer.hikari.HikariDataSource;
import com.zaxxer.hikari.HikariPoolMXBean;
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.SQLTransientConnectionException;
import java.time.Duration;
import javax.sql.DataSource;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.config.BeanPostProcessor;
import org.springframework.jdbc.datasource.DelegatingDataSource;
import org.springframework.stereotype.Component;

/**
 * When the database is down the pages that need it fail at once. If each of them waited, with many visitors all the places of the site
 * would be taken, and also the pages without the database and the check of AWS would get no answer: AWS would then stop a healthy site.
 * A database that is only slow is another thing: there everybody waits their turn, as long as it takes.
 */
@Component
class DatabaseDown implements BeanPostProcessor {

    @Override
    public Object postProcessAfterInitialization(Object bean, String name) {
        return bean instanceof HikariDataSource pool ? new Database(pool) : bean;
    }

    static class Database extends DelegatingDataSource {

        private static final Logger log = LoggerFactory.getLogger(DatabaseDown.class);
        private static final long LONGEST_WAIT = Duration.ofSeconds(30).toNanos();
        /** While it is down only one request in this time tries again, and the others do not wait. */
        private static final long BETWEEN_TRIES = Duration.ofSeconds(1).toNanos();

        private final HikariDataSource pool;
        private boolean down;
        private long lastTry;

        Database(HikariDataSource pool) {
            super(pool);
            this.pool = pool;
        }

        @Override
        public Connection getConnection() throws SQLException {
            if (!canTry()) {
                throw new SQLTransientConnectionException("The database is down");
            }
            long start = System.nanoTime();
            while (true) {
                try {
                    Connection connection = pool.getConnection();
                    found(true);
                    return connection;
                } catch (SQLTransientConnectionException e) {
                    HikariPoolMXBean state = pool.getHikariPoolMXBean();
                    if (state == null || state.getTotalConnections() == 0) {
                        found(false);
                        throw e;
                    }
                    if (System.nanoTime() - start > LONGEST_WAIT) {
                        throw e; // all the connections are busy
                    }
                }
            }
        }

        private synchronized boolean canTry() {
            if (down && System.nanoTime() - lastTry < BETWEEN_TRIES) {
                return false;
            }
            lastTry = System.nanoTime();
            return true;
        }

        private synchronized void found(boolean works) {
            if (down == works) {
                log.warn(works ? "The database is back" : "The database does not answer: the pages that need it fail until it is back");
            }
            down = !works;
        }
    }
}
