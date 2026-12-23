package com.swaploop.order;

import com.swaploop.common.*;
import java.security.Principal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/orders")
record OrderController(OrderService service) {
    @GetMapping
    Api<OrderService.Page> list(Principal user, @RequestParam(required=false) String status,
            @RequestParam(defaultValue="1") int page, @RequestParam(defaultValue="20") int size) {
        return Api.ok(service.list(Long.parseLong(user.getName()), status, page, size));
    }

    @GetMapping("/{id}")
    Api<OrderService.Order> detail(Principal user, @PathVariable String id) {
        return Api.ok(service.detail(Long.parseLong(user.getName()), Ids.parse(id)));
    }

    @PostMapping("/{id}/receive")
    Api<OrderService.Order> receive(Principal user, @PathVariable String id,
                                    @RequestBody(required=false) byte[] body) {
        Problem.require(body == null || body.length == 0);
        return Api.ok(service.receive(Long.parseLong(user.getName()), Ids.parse(id)));
    }
}
