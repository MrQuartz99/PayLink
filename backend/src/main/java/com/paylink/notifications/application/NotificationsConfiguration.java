package com.paylink.notifications.application;

import com.paylink.notifications.domain.TemplateRenderer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Shared beans for the notifications module. */
@Configuration(proxyBeanMethods = false)
public class NotificationsConfiguration {

    @Bean
    public TemplateRenderer templateRenderer() {
        return new TemplateRenderer();
    }
}
