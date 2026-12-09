package com.mineflow.common.exception;

import org.springframework.http.HttpStatus;

/**
 * Also used when a record exists but belongs to another tenant, so that cross-tenant probing
 * cannot discover which identifiers exist.
 */
public class NotFoundException extends ApiException {

    public NotFoundException(String resource, Object id) {
        super(HttpStatus.NOT_FOUND, "not-found", "Resource not found", resource + " " + id + " was not found.");
    }
}
