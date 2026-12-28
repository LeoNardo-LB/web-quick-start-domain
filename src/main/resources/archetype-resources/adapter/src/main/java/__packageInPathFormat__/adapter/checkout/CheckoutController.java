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

/** 下单/支付/取消/查询入口；只转换 HTTP 契约并委托 app 的 AppService 或 Workflow。 */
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

    /** 创建订单并预占库存；成功返回 201 与 Location。 */
    @PostMapping
    public ResponseEntity<CheckoutResponse> checkout(@RequestBody CheckoutRequest request) {
        CheckoutView view = checkoutAppService.checkout(request.toCommand());
        return ResponseEntity.created(URI.create("/api/checkouts/" + view.order().id()))
                .body(CheckoutResponse.from(view));
    }

    /** 查询订单与预占快照；走非事务长流程，非法 ID 400、不存在 404。 */
    @GetMapping("/{orderId}")
    public CheckoutResponse get(@PathVariable String orderId) {
        return CheckoutResponse.from(checkoutInspectionWorkflow.get(orderId));
    }

    /** 支付订单；库存通过领域事件确认，重复支付返回 409。 */
    @PostMapping("/{orderId}/pay")
    public CheckoutResponse pay(@PathVariable String orderId) {
        return CheckoutResponse.from(checkoutAppService.pay(orderId));
    }

    /** 取消订单；库存通过领域事件释放。 */
    @PostMapping("/{orderId}/cancel")
    public CheckoutResponse cancel(@PathVariable String orderId) {
        return CheckoutResponse.from(checkoutAppService.cancel(orderId));
    }

    /** 查询库存可用量；quantity 非正时适配器抛 IllegalArgumentException（400）。 */
    @GetMapping("/availability")
    public AvailabilityResponse availability(@RequestParam String sku, @RequestParam int quantity) {
        return AvailabilityResponse.from(checkoutAppService.availability(sku, quantity));
    }
}