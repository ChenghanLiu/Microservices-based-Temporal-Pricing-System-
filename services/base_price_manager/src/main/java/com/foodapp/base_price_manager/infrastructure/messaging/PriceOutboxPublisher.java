package com.foodapp.base_price_manager.infrastructure.messaging;

import com.foodapp.base_price_manager.infrastructure.persistence.repository.PriceOutboxRepository;
import java.util.concurrent.TimeUnit;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.scheduling.annotation.*;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
@EnableScheduling
@ConditionalOnProperty(name="app.outbox.enabled", havingValue="true", matchIfMissing=true)
public class PriceOutboxPublisher {
    private final PriceOutboxRepository outbox;
    private final KafkaTemplate<String,String> kafka;
    private final String topic;
    public PriceOutboxPublisher(PriceOutboxRepository outbox, KafkaTemplate<String,String> kafka, @Value("${app.kafka.topic}") String topic) {
        this.outbox=outbox; this.kafka=kafka; this.topic=topic;
    }
    @Scheduled(fixedDelayString="${app.outbox.delay-ms:1000}")
    @Transactional
    public void publish() {
        for (var event: outbox.lockPending()) {
            try { kafka.send(topic,event.key(),event.payload()).get(10, TimeUnit.SECONDS); }
            catch (InterruptedException e) { Thread.currentThread().interrupt(); throw new IllegalStateException("Outbox publishing interrupted",e); }
            catch (Exception e) { throw new IllegalStateException("Kafka publish failed; outbox remains pending",e); }
            outbox.markPublished(event.id());
        }
    }
}
