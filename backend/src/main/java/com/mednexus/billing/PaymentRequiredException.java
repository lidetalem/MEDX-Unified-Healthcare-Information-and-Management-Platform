package com.mednexus.billing;

import com.mednexus.common.ApiException;
import org.springframework.http.HttpStatus;

/** A chargeable service has neither been paid for nor approved. */
public class PaymentRequiredException extends ApiException {
    public PaymentRequiredException(String message) {
        super(HttpStatus.PAYMENT_REQUIRED, message);
    }
}
