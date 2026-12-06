package com.seaandtea.payment;

import com.seaandtea.exception.CodedException;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;

class OffsiteProviderTest {

    private final OffsiteProvider provider = new OffsiteProvider();

    @Test
    void doesNotCollectMoney() {
        assertEquals("OFFSITE", provider.id());
        assertFalse(provider.collectsMoney());
    }

    @Test
    void checkoutAndRefundAreDisabled() {
        CodedException checkout = assertThrows(CodedException.class, () -> provider.startCheckout(null));
        assertEquals(409, checkout.getStatus());
        assertEquals("SITE_PAYMENTS_DISABLED", checkout.getCode());
        CodedException webhook = assertThrows(CodedException.class, () -> provider.handleWebhook(null));
        assertEquals(404, webhook.getStatus());
    }
}
