package com.seaandtea.payment;

import com.seaandtea.entity.Booking;
import com.seaandtea.exception.CodedException;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.Map;

@Component
@ConditionalOnProperty(name = "payments.mode", havingValue = "OFFSITE", matchIfMissing = true)
public class OffsiteProvider implements PaymentProvider {

    @Override
    public String id() {
        return "OFFSITE";
    }

    @Override
    public boolean collectsMoney() {
        return false;
    }

    @Override
    public Map<String, Object> startCheckout(Booking booking) {
        throw new SiteCheckoutDisabled();
    }

    @Override
    public void handleWebhook(HttpServletRequest request) {
        throw new CodedException(404, "NOT_FOUND", "Not found");
    }

    @Override
    public void refund(Booking booking, BigDecimal amount) {
        throw new SiteCheckoutDisabled();
    }
}
