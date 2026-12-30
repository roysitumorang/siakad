package com.roysitumorang.siakad.api;

import com.roysitumorang.siakad.cli.KeysCommand;
import com.roysitumorang.siakad.config.ApplicationConfig;
import com.roysitumorang.siakad.config.Environment;
import com.roysitumorang.siakad.helper.Log;
import com.roysitumorang.siakad.models.Role;
import com.roysitumorang.siakad.models.User;
import com.roysitumorang.siakad.repositories.Database;
import com.roysitumorang.siakad.router.Application;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.security.KeyPair;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.Map;
import java.util.Objects;

/**
 * One server for all API tests, on an empty test database and a real Kafka:
 * TEST_DB_URL (its schema public is dropped!) and TEST_KAFKA_BROKERS.
 */
final class TestServer {
    /** Wednesday 2 June 2027, 08:00 in Jakarta: every test class starts at this time. */
    static final Instant START = Instant.parse("2027-06-02T01:00:00Z");
    static final TestClock CLOCK = new TestClock(START);
    static final Application APPLICATION = start();
    static final Database DATABASE = new Database(databaseUrl(), 3);

    private TestServer() {
    }

    static String databaseUrl() {
        String url = Objects.requireNonNullElse(
                System.getenv("TEST_DB_URL"), "postgresql://siakad:siakad@localhost:5432/siakad_test");
        if (!url.contains("test")) {
            throw new IllegalStateException("TEST_DB_URL must name a test database, because it is emptied: " + url);
        }
        return url;
    }

    /** The tests travel through years, and nobody should have to sign in again for that. */
    private static ApplicationConfig withoutTokenEnd(ApplicationConfig config) {
        return new ApplicationConfig(
                config.port(), config.timeZone(), config.shutdownTimeout(), config.databaseUrl(),
                config.databaseMaxConnections(), config.kafkaBrokers(), config.kafkaPrefix(),
                config.kafkaReplicationFactor(), config.jwtIssuer(), config.rsaPrivateKey(), config.rsaPublicKey(),
                Duration.ofDays(36_500), config.loginMaxFailedAttempts(), config.loginLockoutDuration());
    }

    private static Application start() {
        Log.configure();
        try (Database database = new Database(databaseUrl(), 2)) {
            database.run("DROP SCHEMA public CASCADE; CREATE SCHEMA public", null);
        }
        KeyPair keys = KeysCommand.generate();
        Environment environment = new Environment(Map.of(
                "PORT", "0",
                "DB_URL", databaseUrl(),
                "KAFKA_BROKERS", Objects.requireNonNullElse(System.getenv("TEST_KAFKA_BROKERS"), "localhost:9092"),
                "KAFKA_PREFIX", "siakad-test-" + System.currentTimeMillis(),
                "RSA_PRIVATE_KEY", Base64.getEncoder().encodeToString(keys.getPrivate().getEncoded()),
                "RSA_PUBLIC_KEY", Base64.getEncoder().encodeToString(keys.getPublic().getEncoded()),
                "LOGIN_MAX_FAILED_ATTEMPTS", "3"));
        try {
            Application application = new Application(withoutTokenEnd(ApplicationConfig.from(environment)), CLOCK);
            application.start();
            application.services().users().create(
                    new User.Input("admin", "The Admin", Role.ADMIN, null, null, "admin-password"), null);
            return application;
        } catch (IOException exception) {
            throw new UncheckedIOException(exception);
        }
    }
}
