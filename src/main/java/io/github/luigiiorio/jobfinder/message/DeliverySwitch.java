package io.github.luigiiorio.jobfinder.message;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * When Kafka was switched on or off since the last start, everything is sent again, once. A message can still be inside Kafka
 * when it is switched off: it would be missing, or it would arrive much later, over a newer one. Sending twice does no harm.
 */
@Component
class DeliverySwitch {

    private static final Logger log = LoggerFactory.getLogger(DeliverySwitch.class);

    DeliverySwitch(JdbcTemplate jdbcTemplate, TransactionTemplate transactionTemplate,
                   @Value("${jobfinder.kafka.enabled}") boolean kafka) {
        String way = kafka ? "KAFKA" : "DIRECT";
        transactionTemplate.executeWithoutResult(status -> {
            if (jdbcTemplate.update("UPDATE delivery SET way = ? WHERE way <> ?", way, way) > 0) {
                // Empty and not NULL, which means "never sent": a posting closed in the meantime has to go too
                int postings = jdbcTemplate.update("UPDATE job_posting SET sent_version = '' WHERE sent_version IS NOT NULL");
                int readings = jdbcTemplate.update("UPDATE reading SET results_sent = 0 WHERE results > 0");
                log.info("Messages now go {}: {} postings and {} readings are sent again", way, postings, readings);
            }
        });
    }
}
