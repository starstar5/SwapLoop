package com.swaploop.item;

import com.fasterxml.jackson.databind.JsonNode;
import com.swaploop.common.Api;
import java.security.Principal;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api")
record ItemController(ItemService service) {
    @GetMapping("/categories")
    Api<List<ItemMapper.Category>> categories() {
        return Api.ok(service.categories());
    }

    @GetMapping("/items")
    Api<ItemService.Page> items(Principal user, @RequestParam(defaultValue="hall") String scope,
            @RequestParam(required=false) String status, @RequestParam(required=false) String categoryId,
            @RequestParam(defaultValue="item") String categoryScope,
            @RequestParam(defaultValue="") String keyword, @RequestParam(defaultValue="1") int page,
            @RequestParam(defaultValue="20") int size) {
        return Api.ok(service.page(Long.parseLong(user.getName()), scope, status, categoryId, categoryScope, keyword, page, size));
    }

    @GetMapping("/items/{id}")
    Api<ItemService.Item> detail(Principal user, @PathVariable String id) {
        return Api.ok(service.detail(Long.parseLong(user.getName()), ItemService.id(id)));
    }

    @PostMapping("/items")
    @ResponseStatus(HttpStatus.CREATED)
    Api<ItemService.Item> create(Principal user, @RequestBody JsonNode body) {
        return Api.ok(service.create(Long.parseLong(user.getName()), body));
    }

    @PatchMapping("/items/{id}")
    Api<ItemService.Item> edit(Principal user, @PathVariable String id, @RequestBody JsonNode body) {
        return Api.ok(service.edit(Long.parseLong(user.getName()), ItemService.id(id), body));
    }
}
