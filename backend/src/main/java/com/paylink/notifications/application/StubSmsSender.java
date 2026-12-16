package com.paylink.notifications.application;

import com.paylink.notifications.domain.SmsSender;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/** Local/demo SMS adapter that logs the message instead of calling an external provider. */
@Component
public class StubSmsSender implements SmsSender {

    private static final Logger log = LoggerFactory.getLogger(StubSmsSender.class);

    @Override
    public void send(String recipient, String body) {
        log.info("Stub SMS to {}: {}", recipient, body);
    }
}
