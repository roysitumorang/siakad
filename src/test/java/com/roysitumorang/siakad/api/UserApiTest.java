package com.roysitumorang.siakad.api;

import com.roysitumorang.siakad.models.Role;
import java.time.Duration;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** docs/specs/01-users.md, through the API. */
class UserApiTest extends ApiTest {
    private Map<String, Object> newUser(String role) {
        return body(
                "username", "user" + next(),
                "full_name", "Budi Santoso",
                "role", role,
                "password", base64("first-password"));
    }

    @Test
    @DisplayName("USR-01: a route needs a sign-in and the right role")
    void routesCheckTheRole() {
        get(null, "/v1/users/me").expect(401, "please sign in");
        get("not.a.token", "/v1/users/me").expect(401);
        String staff = signInAs(Role.STAFF, null);
        get(staff, "/v1/users/me").expect(200);
        get(staff, "/v1/users").expect(403, "your role may not do this");
    }

    @Test
    @DisplayName("USR-02: a wrong username and a wrong password get the same answer")
    void wrongCredentialsLookTheSame() {
        String unknown = post(null, "/v1/users/sign_in", body("username", "nobody", "password", base64("x")))
                .expect(401).message();
        String wrong = post(null, "/v1/users/sign_in", body("username", "admin", "password", base64("x")))
                .expect(401).message();
        assertEquals(unknown, wrong);
    }

    @Test
    @DisplayName("USR-03: an account locks after too many wrong passwords, and opens again by itself")
    void accountLocks() {
        Map<String, Object> user = newUser("hr");
        post(admin, "/v1/users", user).expect(201);
        Map<String, Object> wrong = body("username", user.get("username"), "password", base64("wrong"));
        for (int attempt = 0; attempt < 3; attempt++) {
            post(null, "/v1/users/sign_in", wrong).expect(401, "wrong username or password");
        }
        Map<String, Object> right = body("username", user.get("username"), "password", user.get("password"));
        post(null, "/v1/users/sign_in", right).expect(401, "locked");
        CLOCK.advance(Duration.ofMinutes(16));
        post(null, "/v1/users/sign_in", right).expect(200);
    }

    @Test
    @DisplayName("USR-04: a new password, a deletion and signing out end the sign-in")
    void tokensEnd() {
        Map<String, Object> user = newUser("finance");
        String id = post(admin, "/v1/users", user).expect(201).id();
        String username = (String) user.get("username");
        String token = signIn(username, "first-password");
        put(token, "/v1/users/me/password", body(
                "current_password", base64("wrong"), "new_password", base64("second-password")))
                .expect(422, "the current password is wrong");
        put(token, "/v1/users/me/password", body(
                "current_password", base64("first-password"), "new_password", base64("second-password"))).expect(204);
        get(token, "/v1/users/me").expect(401);

        token = signIn(username, "second-password");
        delete(token, "/v1/users/sign_out").expect(204);
        get(token, "/v1/users/me").expect(401);

        token = signIn(username, "second-password");
        put(admin, "/v1/users/" + id + "/password", body("new_password", base64("third-password"))).expect(204);
        get(token, "/v1/users/me").expect(401);

        token = signIn(username, "third-password");
        delete(admin, "/v1/users/" + id).expect(204);
        get(token, "/v1/users/me").expect(401);
        get(admin, "/v1/users/" + id).expect(404, "user not found");
    }

    @Test
    @DisplayName("USR-05: an admin can't delete or demote themselves")
    void adminStays() {
        String id = get(admin, "/v1/users/me").expect(200).id();
        delete(admin, "/v1/users/" + id).expect(422);
        put(admin, "/v1/users/" + id, body("username", "admin", "full_name", "The Admin", "role", "hr")).expect(422);
    }

    @Test
    @DisplayName("USR-06: a username is unique, whatever its case, and the password is never shown")
    void usernameIsUnique() {
        Map<String, Object> user = newUser("staff");
        Answer created = post(admin, "/v1/users", user).expect(201);
        assertFalse(created.raw().contains("password_hash"));
        post(admin, "/v1/users", with(user, "username", ((String) user.get("username")).toUpperCase()))
                .expect(422, "username is already in use");
        assertEquals("staff", get(admin, "/v1/users/" + created.id()).expect(200).get("role").asText());
        assertTrue(get(admin, "/v1/users?role=staff&q=BUDI").expect(200).get("total").asInt() >= 1);
    }

    @Test
    @DisplayName("USR-07: an account belongs to whom its role says")
    void accountsBelongToSomeone() {
        post(admin, "/v1/users", newUser("lecturer")).expect(400, "employee_id: is required for a lecturer");
        post(admin, "/v1/users", newUser("student")).expect(400, "student_id: is required for a student");
        get(admin, "/v1/students/me").expect(422, "isn't linked to a student");
    }
}
