package org.smm.archetype.adapter.checkout;

import org.smm.archetype.app.checkout.StockAvailability;

public record AvailabilityResponse(String sku, int requested, int available, boolean enough) {

    public static AvailabilityResponse from(StockAvailability availability) {
        return new AvailabilityResponse(
                availability.sku(),
                availability.requested(),
                availability.available(),
                availability.enough());
    }
}
