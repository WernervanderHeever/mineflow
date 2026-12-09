package com.mineflow.common.exception;

import org.springframework.http.HttpStatus;

public class BusinessRuleException extends ApiException {

    public BusinessRuleException(String type, String detail) {
        super(HttpStatus.UNPROCESSABLE_ENTITY, type, "Business rule violated", detail);
    }
}
