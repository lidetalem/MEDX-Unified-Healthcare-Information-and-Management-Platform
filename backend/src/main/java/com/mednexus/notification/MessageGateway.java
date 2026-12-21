package com.mednexus.notification;

/** Outgoing e-mail / SMS channel. Replace the logging implementation with a real provider when one is chosen. */
public interface MessageGateway {

    void sendEmail(String to, String subject, String body);

    void sendSms(String phone, String text);
}
