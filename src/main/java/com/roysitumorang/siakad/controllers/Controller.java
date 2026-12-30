package com.roysitumorang.siakad.controllers;

import com.roysitumorang.siakad.router.Router;

/** Adds its routes to the router. */
public interface Controller {
    void mount(Router router);
}
