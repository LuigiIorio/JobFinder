package io.github.luigiiorio.jobfinder.message;

import java.sql.SQLException;

import org.apache.kafka.clients.admin.NewTopic;
import org.apache.kafka.common.config.TopicConfig;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.NestedExceptionUtils;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.dao.TransientDataAccessException;
import org.springframework.kafka.config.TopicBuilder;
import org.springframework.kafka.listener.DefaultErrorHandler;
import org.springframework.kafka.support.ExponentialBackOffWithMaxRetries;
import org.springframework.transaction.CannotCreateTransactionException;
import org.springframework.util.backoff.ExponentialBackOff;
import tools.jackson.core.JacksonException;

/** The topics, and what to do with a message that cannot be saved. */
@Configuration
class KafkaConfiguration {

    private static final Logger log = LoggerFactory.getLogger(KafkaConfiguration.class);
    private static final long FIRST_WAIT = 1_000;
    private static final long LONGEST_WAIT = 60_000;
    /**
     * What PostgreSQL answers when it is there but cannot work, whatever the message: disk or memory full (53), turning off or on (57),
     * a broken disk (58), only reading allowed (25006). Spring does not tell these apart from a message that is wrong.
     */
    private static final String DATABASE_CANNOT_WORK = "5[378].*|25006";

    @Bean
    NewTopic companiesTopic() {
        return topic(Topics.COMPANIES);
    }

    @Bean
    NewTopic postingsTopic() {
        return topic(Topics.POSTINGS);
    }

    @Bean
    NewTopic readingsTopic() {
        return topic(Topics.READINGS);
    }

    /** One partition: everything stays in order. Compacted: the last message of every company and posting is kept forever. */
    private static NewTopic topic(String name) {
        return TopicBuilder.name(name).partitions(1)
                .config(TopicConfig.CLEANUP_POLICY_CONFIG, TopicConfig.CLEANUP_POLICY_COMPACT).build();
    }

    /**
     * The database is down: the message is not the problem, so it is tried until the database is back.
     * Anything else: 3 more times, then it is left out with an ERROR (an email for me), so the messages after it can go on.
     */
    @Bean
    DefaultErrorHandler messagesThatCannotBeSaved() {
        DefaultErrorHandler handler = new DefaultErrorHandler((message, error) ->
                log.error("Message left out, topic {}, key {}: {}", message.topic(), message.key(),
                        NestedExceptionUtils.getMostSpecificCause(error).toString()));
        handler.setBackOffFunction((message, error) -> databaseIsDown(error) ? untilItWorks() : threeTimes());
        handler.addNotRetryableExceptions(JacksonException.class); // it will never become readable
        return handler;
    }

    static boolean databaseIsDown(Throwable error) {
        for (Throwable cause = error; cause != null; cause = cause.getCause()) {
            if (cause instanceof TransientDataAccessException || cause instanceof DataAccessResourceFailureException
                    || cause instanceof CannotCreateTransactionException
                    || cause instanceof SQLException refused && refused.getSQLState() != null
                            && refused.getSQLState().matches(DATABASE_CANNOT_WORK)) {
                return true;
            }
        }
        return false;
    }

    private static ExponentialBackOff untilItWorks() {
        ExponentialBackOff backOff = new ExponentialBackOff(FIRST_WAIT, 2);
        backOff.setMaxInterval(LONGEST_WAIT);
        return backOff;
    }

    private static ExponentialBackOff threeTimes() {
        return new ExponentialBackOffWithMaxRetries(3);
    }
}
