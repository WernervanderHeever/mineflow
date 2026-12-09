package com.mineflow.integration.application.connector;

public record ConnectionTestResult(boolean successful, String message) {

    public static ConnectionTestResult ok(String message) {
        return new ConnectionTestResult(true, message);
    }

    public static ConnectionTestResult failed(String message) {
        return new ConnectionTestResult(false, message);
    }
}
