package com.mineflow.notification.infrastructure;

import java.util.List;

public interface EmailSender {

    void send(List<String> recipients, String subject, String body);
}
