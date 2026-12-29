package io.github.luigiiorio.jobfinder;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.zaxxer.hikari.HikariDataSource;
import com.zaxxer.hikari.HikariPoolMXBean;
import io.github.luigiiorio.jobfinder.DatabaseDown.Database;
import java.sql.Connection;
import java.sql.SQLTransientConnectionException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class DatabaseDownTest {

    private final HikariDataSource pool = mock();
    private final HikariPoolMXBean state = mock();
    private final Database database = new Database(pool);

    @BeforeEach
    void setUp() {
        when(pool.getHikariPoolMXBean()).thenReturn(state);
    }

    @Test
    void whileItIsDownTheOthersDoNotWait() throws Exception {
        when(pool.getConnection()).thenThrow(new SQLTransientConnectionException("timeout"));

        for (int i = 0; i < 50; i++) {
            assertThatThrownBy(database::getConnection).isInstanceOf(SQLTransientConnectionException.class);
        }
        verify(pool, times(1)).getConnection();
    }

    @Test
    void afterAMomentOneRequestFindsItBack() throws Exception {
        Connection connection = mock();
        when(pool.getConnection()).thenThrow(new SQLTransientConnectionException("timeout")).thenReturn(connection);

        assertThatThrownBy(database::getConnection).isInstanceOf(SQLTransientConnectionException.class);
        Thread.sleep(1100);
        assertThat(database.getConnection()).isSameAs(connection);
        assertThat(database.getConnection()).isSameAs(connection);
    }

    /** All the connections are busy: it is only slow. */
    @Test
    void whenItIsBusyEverybodyWaitsTheirTurn() throws Exception {
        Connection connection = mock();
        when(state.getTotalConnections()).thenReturn(10);
        when(pool.getConnection()).thenThrow(new SQLTransientConnectionException("timeout")).thenThrow(new SQLTransientConnectionException("timeout"))
                .thenReturn(connection);

        assertThat(database.getConnection()).isSameAs(connection);
    }
}
