package com.adsagent.infrastructure.outbox;

import java.time.Instant;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
public class OutboxPoller {

    private static final Logger log = LoggerFactory.getLogger(OutboxPoller.class);

    private final OutboxRepository outboxRepository;

    public OutboxPoller(OutboxRepository outboxRepository) {
        this.outboxRepository = outboxRepository;
    }

    @Scheduled(fixedDelayString = "${outbox.poller.delay-ms:5000}")
    @Transactional
    public void publishPendingEvents() {
        List<OutboxEvent> events = outboxRepository.findTop100ByStatusOrderByCreatedAtAsc("PENDING");
        for (OutboxEvent event : events) {
            log.info("Outbox dispatch aggregateType={} eventType={} aggregateId={}",
                event.getAggregateType(), event.getEventType(), event.getAggregateId());
            event.setStatus("PROCESSED");
            event.setProcessedAt(Instant.now());
        }
        if (!events.isEmpty()) {
            outboxRepository.saveAll(events);
        }
    }
}
