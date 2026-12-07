package com.example.busbooking.notification;

import com.example.busbooking.business.service.EmailOutboxDispatcher;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;

/** Background loop that drains the email outbox; runs in every backend instance. */
public class EmailOutboxWorker {
    private static final Logger log = LoggerFactory.getLogger(EmailOutboxWorker.class);

    private final EmailOutboxDispatcher dispatcher;
    private final Counter sent;
    private final Counter failed;
    private final Counter abandoned;

    public EmailOutboxWorker(EmailOutboxDispatcher dispatcher, MeterRegistry meterRegistry) {
        this.dispatcher = dispatcher;
        this.sent = counter(meterRegistry, "sent", "Verification mails sent");
        this.failed = counter(meterRegistry, "failed", "Send attempts that failed and will be retried");
        this.abandoned = counter(meterRegistry, "abandoned", "Verification mails dropped after the last attempt");
    }

    private static Counter counter(MeterRegistry meterRegistry, String outcome, String description) {
        return Counter.builder("email.outbox.deliveries").description(description)
                .tag("outcome", outcome).register(meterRegistry);
    }

    // fixedDelay: the next run starts only after this one ends, so runs never overlap.
    @Scheduled(fixedDelayString = "${email.outbox.poll-interval-ms}")
    public void run() {
        EmailOutboxDispatcher.Result result = dispatcher.dispatchDue();
        sent.increment(result.sent());
        failed.increment(result.failed());
        abandoned.increment(result.abandoned());
        if (result.failed() > 0) { log.warn("Email delivery failed; queued mails will be retried"); }
        if (result.abandoned() > 0) {
            log.warn("Dropped {} verification mail(s) after the last attempt", result.abandoned());
        }
    }
}
