package org.smm.archetype.adapter.checkout;

import java.net.URI;
import org.smm.archetype.app.checkout.CheckoutAppService;
import org.smm.archetype.app.checkout.CheckoutView;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/checkouts")
public class CheckoutController {

    private final CheckoutAppService checkoutAppService;

    public CheckoutController(CheckoutAppService checkoutAppService) {
        this.checkoutAppService = checkoutAppService;
    }

    @PostMapping
    public ResponseEntity<CheckoutResponse> checkout(@RequestBody CheckoutRequest request) {
        CheckoutView view = checkoutAppService.checkout(request.toCommand());
        return ResponseEntity.created(URI.create("/api/checkouts/" + view.order().id()))
                .body(CheckoutResponse.from(view));
    }

    @GetMapping("/{orderId}")
    public CheckoutResponse get(@PathVariable String orderId) {
        return CheckoutResponse.from(checkoutAppService.get(orderId));
    }

    @PostMapping("/{orderId}/pay")
    public CheckoutResponse pay(@PathVariable String orderId) {
        return CheckoutResponse.from(checkoutAppService.pay(orderId));
    }

    @PostMapping("/{orderId}/cancel")
    public CheckoutResponse cancel(@PathVariable String orderId) {
        return CheckoutResponse.from(checkoutAppService.cancel(orderId));
    }

    @GetMapping("/availability")
    public AvailabilityResponse availability(@RequestParam String sku, @RequestParam int quantity) {
        return AvailabilityResponse.from(checkoutAppService.availability(sku, quantity));
    }
}
