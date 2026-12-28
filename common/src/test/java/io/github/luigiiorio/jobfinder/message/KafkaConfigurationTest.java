package io.github.luigiiorio.jobfinder.message;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.ConnectException;

import org.junit.jupiter.api.Test;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.dao.DataIntegrityViolationException;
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

    @Test
    void aMessageThatTheDatabaseRefusesIsNotADatabaseThatIsDown() {
        assertThat(KafkaConfiguration.databaseIsDown(new ListenerExecutionFailedException("listener",
                new DataIntegrityViolationException("empty title")))).isFalse();
    }
}
