package com.mineflow.common.exception;

import org.springframework.http.HttpStatus;

public class ConflictException extends ApiException {

    public ConflictException(String type, String detail) {
        super(HttpStatus.CONFLICT, type, "Conflict", detail);
    }
}
