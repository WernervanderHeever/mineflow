package com.mineflow.identity.application;

import com.mineflow.common.exception.BadRequestException;

final class PasswordPolicy {

    static final int MIN_LENGTH = 12;
    static final int MAX_LENGTH = 128;

    private PasswordPolicy() {
    }

    static void validate(String password) {
        if (password == null || password.length() < MIN_LENGTH || password.length() > MAX_LENGTH) {
            throw new BadRequestException("weak-password",
                    "Passwords must be between " + MIN_LENGTH + " and " + MAX_LENGTH + " characters.");
        }
        if (password.isBlank()) {
            throw new BadRequestException("weak-password", "Passwords cannot be blank.");
        }
    }
}
