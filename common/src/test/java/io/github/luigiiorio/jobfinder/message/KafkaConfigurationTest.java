package io.github.luigiiorio.jobfinder.message;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.ConnectException;
import java.sql.SQLException;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.UncategorizedSQLException;
import org.springframework.kafka.listener.ListenerExecutionFailedException;
import org.springframework.transaction.CannotCreateTransactionException;

/** With the database down no message may be left out: it is not the fault of the message. */
class KafkaConfigurationTest {

    @Test
    void aDatabaseThatIsDownIsRecognized() {
        assertThat(KafkaConfiguration.databaseIsDown(new ListenerExecutionFailedException("listener",
                new CannotCreateTransactionException("no connection", new ConnectException())))).isTrue();
        assertThat(KafkaConfiguration.databaseIsDown(new DataAccessResourceFailureException("connection lost"))).isTrue();
    }

    @ParameterizedTest
    @ValueSource(strings = {"53100", "53200", "57P01", "58030", "25006"})
    void aDatabaseThatIsThereButCannotWorkIsLikeOneThatIsDown(String answer) {
        assertThat(KafkaConfiguration.databaseIsDown(new ListenerExecutionFailedException("listener",
                new UncategorizedSQLException("save", "INSERT", new SQLException("no space left on device", answer))))).isTrue();
    }

    @Test
    void aMessageThatTheDatabaseRefusesIsNotADatabaseThatIsDown() {
        assertThat(KafkaConfiguration.databaseIsDown(new ListenerExecutionFailedException("listener",
                new DataIntegrityViolationException("empty title")))).isFalse();
        assertThat(KafkaConfiguration.databaseIsDown(new UncategorizedSQLException("save", "INSERT",
                new SQLException("invalid byte sequence", "22021")))).isFalse();
    }
}
