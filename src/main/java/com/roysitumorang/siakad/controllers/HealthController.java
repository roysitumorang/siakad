package com.roysitumorang.siakad.controllers;

import com.roysitumorang.siakad.repositories.Database;
import com.roysitumorang.siakad.router.Access;
import com.roysitumorang.siakad.router.Request;
import com.roysitumorang.siakad.router.Response;
import com.roysitumorang.siakad.router.Router;

/** For load balancers and monitoring. */
public final class HealthController implements Controller {
    private final Database database;

    public HealthController(Database database) {
        this.database = database;
    }

    @Override
    public void mount(Router router) {
        router.get("/ping", Access.PUBLIC, request -> Response.ok("pong", null))
                .get("/health", Access.PUBLIC, this::health);
    }

    /** 200 when the database answers, 500 when it doesn't. */
    private Response health(Request request) {
        database.findExactlyOne(row -> row.integer("one"), "SELECT 1 AS one");
        return Response.ok("healthy", null);
    }
}
