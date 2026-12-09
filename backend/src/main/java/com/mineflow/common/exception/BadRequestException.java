package com.mineflow.common.exception;

import org.springframework.http.HttpStatus;

public class BadRequestException extends ApiException {

    public BadRequestException(String type, String detail) {
        super(HttpStatus.BAD_REQUEST, type, "Bad request", detail);
    }
}
