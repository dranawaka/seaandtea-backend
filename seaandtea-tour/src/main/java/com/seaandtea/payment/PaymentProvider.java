package com.seaandtea.payment;

import com.seaandtea.entity.Booking;
import jakarta.servlet.http.HttpServletRequest;

import java.math.BigDecimal;
import java.util.Map;

/**
 * How a booking could be paid later. The only active bean while
 * {@code payments.mode} is {@code OFFSITE} does not collect money.
 */
public interface PaymentProvider {

    String id();

    boolean collectsMoney();

    Map<String, Object> startCheckout(Booking booking);

    void handleWebhook(HttpServletRequest request);

    void refund(Booking booking, BigDecimal amount);
}
