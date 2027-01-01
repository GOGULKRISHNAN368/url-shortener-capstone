package com.gogul.urlshortener.config;

import com.gogul.urlshortener.analytics.ClickEvent;
import com.gogul.urlshortener.analytics.AnalyticsMetrics;
import org.apache.kafka.clients.admin.NewTopic;
import org.apache.kafka.common.TopicPartition;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.annotation.EnableKafka;
import org.springframework.kafka.config.ConcurrentKafkaListenerContainerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.listener.DefaultErrorHandler;
import org.springframework.kafka.listener.DeadLetterPublishingRecoverer;
import org.springframework.kafka.support.serializer.JsonDeserializer;
import org.springframework.util.backoff.FixedBackOff;

@Configuration
@EnableKafka
public class KafkaAnalyticsConfig {

    @Bean
    NewTopic clickEventsTopic(
            @Value("${app.analytics.click-topic:shortly-click-events}") String topic,
            @Value("${app.analytics.topic-partitions:3}") int partitions,
            @Value("${app.analytics.topic-replication-factor:1}") short replicationFactor) {
        return new NewTopic(topic, partitions, replicationFactor);
    }

    @Bean
    NewTopic clickEventsDltTopic(
            @Value("${app.analytics.dlt-topic:shortly-click-events-dlt}") String topic,
            @Value("${app.analytics.topic-partitions:3}") int partitions,
            @Value("${app.analytics.topic-replication-factor:1}") short replicationFactor) {
        return new NewTopic(topic, partitions, replicationFactor);
    }

    @Bean
    DefaultErrorHandler analyticsErrorHandler(
            KafkaTemplate<String, ClickEvent> template,
            AnalyticsMetrics metrics,
            @Value("${app.analytics.dlt-topic:shortly-click-events-dlt}") String dltTopic,
            @Value("${app.analytics.retry-backoff-ms:1000}") long backoffMs,
            @Value("${app.analytics.retry-attempts:3}") long retries) {
        DeadLetterPublishingRecoverer recoverer = new DeadLetterPublishingRecoverer(
                template, (record, exception) -> new TopicPartition(record.topic().equals("shortly-link-events") ? "shortly-link-events-dlt" : dltTopic, record.partition()));
        recoverer.setFailIfSendResultIsError(true);
        return new DefaultErrorHandler((record, exception) -> {
            recoverer.accept(record, exception);
            metrics.deadLettered();
        }, new FixedBackOff(backoffMs, retries));
    }

    @Bean
    ConcurrentKafkaListenerContainerFactory<String, ClickEvent> kafkaListenerContainerFactory(
            org.springframework.kafka.core.ConsumerFactory<String, ClickEvent> consumerFactory,
            DefaultErrorHandler errorHandler,
            @Value("${app.analytics.consumer-concurrency:2}") int concurrency) {
        ConcurrentKafkaListenerContainerFactory<String, ClickEvent> factory = new ConcurrentKafkaListenerContainerFactory<>();
        factory.setConsumerFactory(consumerFactory);
        factory.setConcurrency(Math.max(1, concurrency));
        factory.setCommonErrorHandler(errorHandler);
        factory.getContainerProperties().setAckMode(org.springframework.kafka.listener.ContainerProperties.AckMode.RECORD);
        return factory;
    }
}
