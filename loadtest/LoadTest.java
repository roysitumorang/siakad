import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyFactory;
import java.security.PrivateKey;
import java.security.Signature;
import java.security.spec.PKCS8EncodedKeySpec;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Queue;
import java.util.Random;
import java.util.TreeMap;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Puts a running server under load and prints requests per second, latencies and memory. See docs/LOAD_TEST.md.
 *
 * <pre>java -cp 'target/libs/*' loadtest/LoadTest.java http://localhost:8080 admin password scenario clients seconds
 * [server's pid]</pre>
 *
 * Each client sends its next request when it has the answer to the last one, without a pause: 50 clients are far more
 * than 50 students, who also read and think. Scenarios:
 *
 * <ul>
 *   <li>sign_in: students sign in
 *   <li>browse: signed-in students look at the classes of a course
 *   <li>krs: signed-in students make their whole study plan, each student once, and all want class A first
 *   <li>popular: krs with the 2,000 students of 4 programs only, so that their classes fill up
 *   <li>morning: krs, while one client in five signs students in
 * </ul>
 */
public final class LoadTest {
    private static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();
    private static final ObjectMapper JSON = new ObjectMapper();
    private static final int WARM_UP_SECONDS = 10;

    private record Account(String userId, String username) {
    }

    private record Answer(int status, String message, JsonNode data) {
    }

    private static String server;
    private static String password;
    private static PrivateKey privateKey;
    private static final Queue<Account> STUDENTS = new ConcurrentLinkedQueue<>();
    private static String periodId;
    private static final List<String> COURSES = new ArrayList<>();
    private static volatile boolean isMeasuring;
    /** Latencies in microseconds, one list per operation and client, so that clients never wait for each other. */
    private static final Map<String, List<Long>> LATENCIES = new ConcurrentHashMap<>();
    private static final Map<String, Integer> ANSWERS = new ConcurrentHashMap<>();
    private static final AtomicInteger PLANS = new AtomicInteger();

    public static void main(String[] arguments) throws Exception {
        server = arguments[0];
        password = Base64.getEncoder().encodeToString(arguments[2].getBytes(StandardCharsets.UTF_8));
        String scenario = arguments[3];
        int clients = Integer.parseInt(arguments[4]);
        int seconds = Integer.parseInt(arguments[5]);
        prepare(arguments[1]);
        if (scenario.equals("popular")) {
            // the programs 55001 to 55004; the code comes after the 2 digits of the year
            STUDENTS.removeIf(account -> account.username().substring(2, 7).compareTo("55004") > 0);
        }
        System.out.printf("%s: %d clients, %d s after %d s of warming up%n", scenario, clients, seconds, WARM_UP_SECONDS);

        long end = System.nanoTime() + Duration.ofSeconds(WARM_UP_SECONDS + seconds).toNanos();
        List<Thread> threads = new ArrayList<>();
        for (int client = 0; client < clients; client++) {
            int number = client;
            threads.add(Thread.startVirtualThread(() -> {
                while (System.nanoTime() < end && run(scenario, number)) {
                    // the next student
                }
            }));
        }
        Thread.sleep(Duration.ofSeconds(WARM_UP_SECONDS));
        isMeasuring = true;
        for (Thread thread : threads) {
            thread.join();
        }
        report(seconds);
        if (arguments.length > 6) {
            for (String line : Files.readAllLines(Path.of("/proc", arguments[6], "status"))) {
                if (line.startsWith("VmRSS") || line.startsWith("VmHWM")) {
                    System.out.println("  server " + line.replaceAll("\\s+", " "));
                }
            }
        }
    }

    /** Reads the accounts of the students, the semester and some of its courses. */
    private static void prepare(String admin) throws Exception {
        String token = send(null, "POST", "/v1/users/sign_in", signIn(admin)).data().get("id_token").asText();
        List<Account> accounts = new ArrayList<>();
        for (int page = 1; ; page++) {
            JsonNode rows = send(token, "GET", "/v1/users?role=student&limit=100&page=" + page, null).data().get("rows");
            rows.forEach(row -> accounts.add(new Account(row.get("id").asText(), row.get("username").asText())));
            if (rows.size() < 100) {
                break;
            }
        }
        // the same order in every run, so that two runs on the same seed do the same
        Collections.shuffle(accounts, new Random(1));
        STUDENTS.addAll(accounts);
        periodId = send(token, "GET", "/v1/academic_periods/current", null).data().get("id").asText();
        send(token, "GET", "/v1/classes?limit=100&period_id=" + periodId, null).data().get("rows")
                .forEach(row -> COURSES.add(row.get("course_id").asText()));
        String key = System.getenv("RSA_PRIVATE_KEY");
        if (key != null) {
            privateKey = KeyFactory.getInstance("RSA")
                    .generatePrivate(new PKCS8EncodedKeySpec(Base64.getDecoder().decode(key)));
        }
    }

    /** One student. Returns false when there are none left. */
    private static boolean run(String scenario, int client) {
        Account account = STUDENTS.poll();
        if (account == null) {
            return false;
        }
        String part = switch (scenario) {
            case "popular" -> "krs";
            case "morning" -> client % 5 == 0 ? "sign_in" : "krs";
            default -> scenario;
        };
        switch (part) {
            case "sign_in" -> measure("sign_in", client, null, "POST", "/v1/users/sign_in", signIn(account.username()));
            case "browse" -> {
                String token = tokenOf(account);
                for (int count = 0; count < 20; count++) {
                    String course = COURSES.get(ThreadLocalRandom.current().nextInt(COURSES.size()));
                    measure("classes", client, token, "GET",
                            "/v1/classes?period_id=" + periodId + "&course_id=" + course, null);
                }
            }
            case "krs" -> makePlan(client, tokenOf(account));
            default -> throw new IllegalArgumentException("no scenario " + scenario);
        }
        return true;
    }

    /** What an app does for a student from opening the page to handing in the plan. */
    private static void makePlan(int client, String token) {
        JsonNode me = measure("read", client, token, "GET", "/v1/students/me", null).data();
        JsonNode semesters = measure("read", client, token, "GET", "/v1/students/me/semesters", null).data();
        measure("read", client, token, "GET", "/v1/academic_periods/current", null);
        Answer curriculum = measure(
                "read", client, token, "GET", "/v1/curricula/" + me.get("curriculum_id").asText(), null);
        Answer plan = measure(
                "open", client, token, "POST", "/v1/study_plans", "{\"period_id\":\"" + periodId + "\"}");
        if (plan.status() != 201) {
            return;
        }
        String path = "/v1/study_plans/" + plan.data().get("id").asText();
        int semester = semesters.get(semesters.size() - 1).get("semester_number").asInt();
        for (JsonNode course : curriculum.data().get("courses")) {
            if (course.get("semester").asInt() == semester) {
                choose(client, token, path, course.get("course_id").asText());
            }
        }
        measure("submit", client, token, "POST", path + "/submit", null);
        measure("read", client, token, "GET", path, null);
        if (isMeasuring) {
            PLANS.incrementAndGet();
        }
    }

    /** Class A first, like everyone; then the others until one has a seat and fits. */
    private static void choose(int client, String token, String path, String courseId) {
        List<JsonNode> classes = new ArrayList<>();
        measure("classes", client, token, "GET", "/v1/classes?period_id=" + periodId + "&course_id=" + courseId, null)
                .data().get("rows").forEach(classes::add);
        classes.sort((one, other) -> one.get("name").asText().compareTo(other.get("name").asText()));
        for (JsonNode courseClass : classes) {
            Answer answer = measure("choose", client, token, "POST", path + "/classes",
                    "{\"class_id\":\"" + courseClass.get("id").asText() + "\"}");
            if (!answer.message().contains("full") && !answer.message().contains("at the same time")) {
                return;
            }
        }
    }

    private static String signIn(String username) {
        return "{\"username\":\"" + username + "\",\"password\":\"" + password + "\"}";
    }

    /** The token of a student whose row in access_tokens the seed wrote. So nobody waits for thousands of sign-ins. */
    private static String tokenOf(Account account) {
        Base64.Encoder encoder = Base64.getUrlEncoder().withoutPadding();
        String claims = "{\"iss\":\"siakad\",\"sub\":\"%s\",\"jti\":\"%s\",\"iat\":0,\"exp\":9000000000}"
                .formatted(account.userId(), account.userId());
        String content = encoder.encodeToString("{\"alg\":\"RS256\",\"typ\":\"JWT\"}".getBytes(StandardCharsets.UTF_8))
                + "." + encoder.encodeToString(claims.getBytes(StandardCharsets.UTF_8));
        try {
            Signature signature = Signature.getInstance("SHA256withRSA");
            signature.initSign(privateKey);
            signature.update(content.getBytes(StandardCharsets.US_ASCII));
            return content + "." + encoder.encodeToString(signature.sign());
        } catch (java.security.GeneralSecurityException exception) {
            throw new IllegalStateException("env RSA_PRIVATE_KEY must be the server's", exception);
        }
    }

    private static Answer measure(
            String operation, int client, String token, String method, String path, String body) {
        long start = System.nanoTime();
        Answer answer = send(token, method, path, body);
        if (isMeasuring) {
            LATENCIES.computeIfAbsent(operation + " " + client, key -> new ArrayList<>())
                    .add((System.nanoTime() - start) / 1_000);
            // course codes and numbers differ for everyone; the kind of refusal is what counts
            String message = answer.status() < 400 ? "" : " " + answer.message().replaceAll("[\\d-]+( [A-D]\\b)?", "…");
            ANSWERS.merge(operation + " " + answer.status() + message, 1, Integer::sum);
        }
        return answer;
    }

    private static Answer send(String token, String method, String path, String body) {
        HttpRequest.Builder request = HttpRequest.newBuilder(URI.create(server + path))
                .timeout(Duration.ofSeconds(60))
                .method(method, body == null
                        ? HttpRequest.BodyPublishers.noBody()
                        : HttpRequest.BodyPublishers.ofString(body));
        if (token != null) {
            request.header("Authorization", "Bearer " + token);
        }
        try {
            HttpResponse<byte[]> response = HTTP.send(request.build(), HttpResponse.BodyHandlers.ofByteArray());
            JsonNode envelope = JSON.readTree(response.body());
            return new Answer(response.statusCode(), envelope.get("message").asText(), envelope.get("data"));
        } catch (Exception exception) {
            return new Answer(599, exception.getClass().getSimpleName(), JSON.createObjectNode());
        }
    }

    private static void report(int seconds) {
        Map<String, List<Long>> operations = new TreeMap<>();
        LATENCIES.forEach((key, values) -> {
            operations.computeIfAbsent(key.split(" ")[0], name -> new ArrayList<>()).addAll(values);
            operations.computeIfAbsent("(all)", name -> new ArrayList<>()).addAll(values);
        });
        System.out.printf("  %-8s %9s %9s %9s %9s %9s%n", "", "req/s", "p50 ms", "p95 ms", "p99 ms", "max ms");
        operations.forEach((name, values) -> {
            long[] sorted = values.stream().mapToLong(Long::longValue).sorted().toArray();
            System.out.printf("  %-8s %9.0f %9.1f %9.1f %9.1f %9.1f%n", name, (double) sorted.length / seconds,
                    at(sorted, 0.50), at(sorted, 0.95), at(sorted, 0.99), at(sorted, 1));
        });
        if (PLANS.get() > 0) {
            System.out.printf("  %.1f finished study plans per second%n", (double) PLANS.get() / seconds);
        }
        if (STUDENTS.isEmpty()) {
            System.out.println("  WARNING: the students ran out before the end, so the rates are too low");
        }
        new TreeMap<>(ANSWERS).forEach((answer, count) -> System.out.println("  " + count + " × " + answer));
    }

    private static double at(long[] sorted, double part) {
        return sorted[Math.min(sorted.length - 1, (int) (sorted.length * part))] / 1_000.0;
    }
}
