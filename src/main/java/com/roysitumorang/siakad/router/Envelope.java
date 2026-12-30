package com.roysitumorang.siakad.router;

import java.time.Instant;

/** The JSON around every answer, the same as laukpauk's helper.Response. */
public record Envelope(
        String requestId,
        String requestUrl,
        int statusCode,
        String status,
        String message,
        Instant timestamp,
        String latency,
        Object data) {
}
