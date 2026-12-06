package com.seaandtea.payment;

import com.seaandtea.exception.CodedException;

public class SiteCheckoutDisabled extends CodedException {

    public SiteCheckoutDisabled() {
        super(409, "SITE_PAYMENTS_DISABLED", "On-site payment is not available");
    }
}
