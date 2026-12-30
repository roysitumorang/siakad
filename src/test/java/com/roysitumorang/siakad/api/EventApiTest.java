package com.roysitumorang.siakad.api;

import com.roysitumorang.siakad.helper.CampusClock;
import com.roysitumorang.siakad.models.Event;
import com.roysitumorang.siakad.models.EventName;
import com.roysitumorang.siakad.repositories.EventRepository;
import com.roysitumorang.siakad.services.EventService;
import java.time.ZoneOffset;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/** docs/specs/15-events.md, with the real Kafka and PostgreSQL. */
class EventApiTest extends ApiTest {
    private long count(String sql, Object... parameters) {
        return DATABASE.findExactlyOne(row -> row.number("total"), sql, parameters);
    }

    private long waiting(UUID recordId) {
        return count("SELECT count(*) AS total FROM outbox_events WHERE record_id = $1", recordId);
    }

    @Test
    @DisplayName("EVT-01: an event of a transaction that rolls back never exists")
    void eventsRollBack() {
        UUID recordId = UUID.randomUUID();
        assertThrows(IllegalStateException.class, () -> DATABASE.inTransaction(transaction -> {
            TestServer.APPLICATION.services().events().publish(transaction, EventName.INVOICE_PAID, recordId);
            throw new IllegalStateException("something fails after publishing");
        }));
        assertEquals(0, waiting(recordId));
    }

    @Test
    @DisplayName("EVT-04: a failing event waits longer each time, then goes to the dead topic")
    void failingEventsRetry() {
        // no such invoice exists, so its handler fails every time
        UUID recordId = UUID.randomUUID();
        DATABASE.inTransaction(transaction -> {
            TestServer.APPLICATION.services().events().publish(transaction, EventName.INVOICE_PAID, recordId);
            return null;
        });
        for (int attempts = 1; attempts < Event.MAXIMUM_ATTEMPTS; attempts++) {
            int expected = attempts;
            eventually("attempt " + attempts + " failed", () -> count(
                    "SELECT count(*) AS total FROM outbox_events WHERE record_id = $1 AND attempts = $2",
                    recordId, expected) == 1);
            CLOCK.advance(Event.retryDelay(attempts));
        }
        eventually("the outbox is empty: the event is in the dead topic", () -> waiting(recordId) == 0);
        assertEquals(0, count("SELECT count(*) AS total FROM processed_events WHERE event_id = $1", recordId));
    }

    @Test
    @DisplayName("EVT-02: more events than one batch all reach their handler")
    void everyEventArrives() {
        long before = count("SELECT count(*) AS total FROM processed_events");
        DATABASE.inTransaction(transaction -> {
            for (int index = 0; index < 250; index++) {
                // a class that doesn't exist: the handler has nothing to do
                TestServer.APPLICATION.services().events()
                        .publish(transaction, EventName.CLASS_GRADED, UUID.randomUUID());
            }
            return null;
        });
        eventually("all are handled", () ->
                count("SELECT count(*) AS total FROM processed_events") >= before + 250);
    }

    @Test
    @DisplayName("EVT-03: an event that is delivered twice is handled once")
    void eventsAreHandledOnce() {
        AtomicInteger handled = new AtomicInteger();
        EventService events = new EventService(
                DATABASE, new EventRepository(), new CampusClock(CLOCK, ZoneOffset.UTC));
        events.on(EventName.INVOICE_PAID, (transaction, event) -> handled.incrementAndGet());
        Event event = new Event(
                UUID.randomUUID(), EventName.INVOICE_PAID.value(), UUID.randomUUID(), 0, null, CLOCK.instant());
        events.handle(event);
        events.handle(event);
        assertEquals(1, handled.get());
    }
}
