package com.mednexus.notification;

import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

/** Default gateway: writes the message to the log instead of sending it. */
@Slf4j
@Component
public class LoggingMessageGateway implements MessageGateway {

    @Override
    public void sendEmail(String to, String subject, String body) {
        log.info("[EMAIL to={}] {} - {}", to, subject, body);
    }

    @Override
    public void sendSms(String phone, String text) {
        log.info("[SMS to={}] {}", phone, text);
    }
}
