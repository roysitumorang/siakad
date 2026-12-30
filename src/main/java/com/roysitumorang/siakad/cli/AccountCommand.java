package com.roysitumorang.siakad.cli;

import com.roysitumorang.siakad.config.ApplicationConfig;
import com.roysitumorang.siakad.config.Environment;
import com.roysitumorang.siakad.helper.CampusClock;
import com.roysitumorang.siakad.models.Role;
import com.roysitumorang.siakad.models.User;
import com.roysitumorang.siakad.repositories.Database;
import com.roysitumorang.siakad.repositories.UserRepository;
import com.roysitumorang.siakad.services.TokenService;
import com.roysitumorang.siakad.services.UserService;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.util.Objects;

/** {@code account create_admin}: the first account, which then creates the others through the API. */
final class AccountCommand {
    private AccountCommand() {
    }

    static void createAdmin(String username, String fullName) throws IOException {
        ApplicationConfig config = ApplicationConfig.from(Environment.load());
        String password = readPassword();
        if (password.length() < 8) {
            throw new IllegalArgumentException("the password must be at least 8 characters");
        }
        try (Database database = new Database(config.databaseUrl(), 2)) {
            UserService userService = new UserService(
                    database,
                    new UserRepository(),
                    new TokenService(config.jwtIssuer(), config.rsaPrivateKey(), config.rsaPublicKey()),
                    new CampusClock(Clock.systemUTC(), config.timeZone()),
                    config);
            User admin = userService.create(new User.Input(username, fullName, Role.ADMIN, null, null, password), null);
            System.out.println("admin " + admin.username() + " created");
        }
    }

    /** From the keyboard without showing it, or the first line of a pipe in scripts. */
    private static String readPassword() throws IOException {
        if (System.console() != null && System.console().isTerminal()) {
            return new String(System.console().readPassword("Password: "));
        }
        return Objects.requireNonNullElse(
                new BufferedReader(new InputStreamReader(System.in, StandardCharsets.UTF_8)).readLine(),
                "");
    }
}
