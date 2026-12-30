package com.roysitumorang.siakad.router;

import com.roysitumorang.siakad.helper.ApplicationException;
import com.roysitumorang.siakad.models.Role;
import java.util.Arrays;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RouterTest {
    private static final Router.Handler HANDLER = request -> Response.noContent();

    @Test
    @DisplayName("finds the route by method and path, and reads the parameters of the path")
    void find() {
        Router router = new Router()
                .get("/v1/students/me", Access.SIGNED_IN, HANDLER)
                .get("/v1/students/{id}", Access.SIGNED_IN, HANDLER)
                .post("/v1/students/{id}/cancel", Access.ADMIN, HANDLER);
        assertEquals("/v1/students/me", router.find("GET", "/v1/students/me").orElseThrow().route().path());
        assertEquals("7", router.find("GET", "/v1/students/7").orElseThrow().pathParameters().get("id"));
        assertEquals("7", router.find("POST", "/v1/students/7/cancel").orElseThrow().pathParameters().get("id"));
        assertTrue(router.find("DELETE", "/v1/students/7").isEmpty());
        assertTrue(router.find("GET", "/v1/students/7/").isEmpty());
        assertTrue(router.find("GET", "/v1/students").isEmpty());
    }

    @Test
    @DisplayName("USR-01: a route is open to its roles, and always to an admin")
    void access() {
        Access access = Access.only(Role.HR);
        assertTrue(access.allows(Role.HR));
        assertTrue(access.allows(Role.ADMIN));
        assertFalse(access.allows(Role.STUDENT));
        assertTrue(Arrays.stream(Role.values()).allMatch(Access.SIGNED_IN::allows));
        assertEquals("admin, hr", access.describe());
        assertEquals("admin", Access.ADMIN.describe());
    }

    @Test
    @DisplayName("reads the query string")
    void parseQuery() {
        assertEquals(Map.of("q", "budi kita", "page", "2", "low", ""), ApiServer.parseQuery("q=budi%20kita&page=2&low"));
        assertEquals(Map.of(), ApiServer.parseQuery(null));
        assertThrows(ApplicationException.class, () -> ApiServer.parseQuery("q=%zz"));
    }
}
