package com.paylink.notifications.application;

import com.paylink.notifications.domain.PushSender;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/** Local/demo push adapter that logs the message instead of calling an external provider. */
@Component
public class StubPushSender implements PushSender {

    private static final Logger log = LoggerFactory.getLogger(StubPushSender.class);

    @Override
    public void send(String recipient, String body) {
        log.info("Stub PUSH to {}: {}", recipient, body);
    }
}
