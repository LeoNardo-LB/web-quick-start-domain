package ${package}.adapter.checkout;

import java.net.URI;
import ${package}.app.workflow.checkout.CheckoutAppService;
import ${package}.app.workflow.checkout.CheckoutInspectionWorkflow;
import ${package}.app.workflow.checkout.CheckoutView;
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
    private final CheckoutInspectionWorkflow checkoutInspectionWorkflow;

    public CheckoutController(CheckoutAppService checkoutAppService,
            CheckoutInspectionWorkflow checkoutInspectionWorkflow) {
        this.checkoutAppService = checkoutAppService;
        this.checkoutInspectionWorkflow = checkoutInspectionWorkflow;
    }

    @PostMapping
    public ResponseEntity<CheckoutResponse> checkout(@RequestBody CheckoutRequest request) {
        CheckoutView view = checkoutAppService.checkout(request.toCommand());
        return ResponseEntity.created(URI.create("/api/checkouts/" + view.order().id()))
                .body(CheckoutResponse.from(view));
    }

    @GetMapping("/{orderId}")
    public CheckoutResponse get(@PathVariable String orderId) {
        return CheckoutResponse.from(checkoutInspectionWorkflow.get(orderId));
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