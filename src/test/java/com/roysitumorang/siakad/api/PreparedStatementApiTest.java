package com.roysitumorang.siakad.api;

import com.roysitumorang.siakad.models.PageRequest;
import com.roysitumorang.siakad.models.User;
import com.roysitumorang.siakad.repositories.Database;
import com.roysitumorang.siakad.repositories.UserRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** PostgreSQL must plan a statement once, not for every request. */
class PreparedStatementApiTest extends ApiTest {
    private static long countPrepared(Database database, String mark) {
        return database.findExactlyOne(
                row -> row.number("total"),
                "SELECT count(*) AS total FROM pg_prepared_statements WHERE statement LIKE $1",
                "%" + mark + "%");
    }

    @Test
    @DisplayName("a long statement stays prepared")
    void longStatementsStayPrepared() {
        // one connection, because each has its own prepared statements
        try (Database database = new Database(TestServer.databaseUrl(), 1)) {
            String sql = "SELECT $1::bigint AS total /* long_one " + "x".repeat(8_000) + " */";
            for (long value = 1; value <= 3; value++) {
                long answer = database.findExactlyOne(row -> row.number("total"), sql, value);
                assertEquals(value, answer);
            }
            assertEquals(1, countPrepared(database, "long\\_one"));
        }
    }

    @Test
    @DisplayName("every page of a list is the same statement")
    void pagesShareAStatement() {
        try (Database database = new Database(TestServer.databaseUrl(), 1)) {
            for (int page = 1; page <= 3; page++) {
                new UserRepository().findUsers(database, new User.Filter(null, null), new PageRequest(page, page));
            }
            assertEquals(1, countPrepared(database, "AS page USING (id)"));
        }
    }
}
