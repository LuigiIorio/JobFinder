-- One row: the Kafka that got the messages already sent. If another one answers, it is empty and everything goes again (KafkaServer).
CREATE TABLE kafka_server (
    id TEXT NOT NULL
);
