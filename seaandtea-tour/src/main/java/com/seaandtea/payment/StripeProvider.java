package com.seaandtea.payment;

import com.seaandtea.entity.Booking;
import com.seaandtea.service.PaymentService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.Map;

/**
 * Wraps the existing Stripe service. Registered only when payments.mode=STRIPE.
 * Behaviour of intent, confirm, and the webhook is unchanged in that mode.
 */
@Component
@ConditionalOnProperty(name = "payments.mode", havingValue = "STRIPE")
public class StripeProvider implements PaymentProvider {

    private final PaymentService paymentService;

    public StripeProvider(PaymentService paymentService) {
        this.paymentService = paymentService;
    }

    @Override
    public String id() {
        return "STRIPE";
    }

    @Override
    public boolean collectsMoney() {
        return true;
    }

    @Override
    public Map<String, Object> startCheckout(Booking booking) {
        throw new IllegalStateException("Use the Stripe intent endpoint");
    }

    @Override
    public void handleWebhook(HttpServletRequest request) {
        try {
            String payload = new String(request.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
            String signature = request.getHeader("Stripe-Signature");
            paymentService.handleWebhook(payload, signature);
        } catch (RuntimeException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new IllegalStateException("Payment webhook failed");
        }
    }

    @Override
    public void refund(Booking booking, BigDecimal amount) {
        throw new SiteCheckoutDisabled();
    }

    public PaymentService stripe() {
        return paymentService;
    }
}
