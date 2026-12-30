package com.roysitumorang.siakad.models;

import java.util.Arrays;
import java.util.List;

/**
 * Everything that is told through Kafka, with the topic it goes to; env KAFKA_PREFIX comes in front of the topic.
 * docs/specs/15-events.md says who listens.
 */
public enum EventName implements TextValue {
    INVOICE_PAID("invoice.paid", "finance"),
    CLASS_GRADED("class.graded", "academic"),
    GRADE_CORRECTED("grade.corrected", "academic");

    /** Where an event goes after its last failed attempt, for a person to look at. */
    public static final String DEAD_TOPIC = "dead";

    private final String text;
    private final String topic;

    EventName(String text, String topic) {
        this.text = text;
        this.topic = topic;
    }

    @Override
    public String value() {
        return text;
    }

    public String topic() {
        return topic;
    }

    public static List<String> topics() {
        return Arrays.stream(values()).map(EventName::topic).distinct().toList();
    }
}
