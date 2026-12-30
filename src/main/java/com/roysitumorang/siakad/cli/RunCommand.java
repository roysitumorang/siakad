package com.roysitumorang.siakad.cli;

import com.roysitumorang.siakad.config.ApplicationConfig;
import com.roysitumorang.siakad.config.Environment;
import com.roysitumorang.siakad.helper.Log;
import com.roysitumorang.siakad.router.Application;
import java.io.IOException;
import java.time.Clock;

/** {@code run}: starts the server and stops it gracefully on SIGTERM or Ctrl-C. */
final class RunCommand {
    private RunCommand() {
    }

    static void run() throws IOException {
        Application application = new Application(ApplicationConfig.from(Environment.load()), Clock.systemUTC());
        Runtime.getRuntime().addShutdownHook(Thread.ofPlatform().name("shutdown").unstarted(() -> {
            try {
                application.close();
            } catch (Exception exception) {
                Log.error("RunCommand-run", "ErrClose", exception);
            }
        }));
        application.start();
    }
}
