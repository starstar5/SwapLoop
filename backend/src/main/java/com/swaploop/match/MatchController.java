package com.swaploop.match;

import com.swaploop.common.*;
import java.security.Principal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/matches")
record MatchController(MatchQueries queries, ExchangeService exchange) {
    @GetMapping
    Api<MatchQueries.Page<MatchQueries.Match>> list(Principal user, @RequestParam(required=false) String status,
            @RequestParam(defaultValue="1") int page, @RequestParam(defaultValue="20") int size) {
        return Api.ok(queries.list(Long.parseLong(user.getName()), status, page, size));
    }

    @GetMapping("/{id}")
    Api<MatchQueries.Match> detail(Principal user, @PathVariable String id) {
        return Api.ok(queries.detail(Long.parseLong(user.getName()), Ids.parse(id)));
    }

    @PostMapping("/{id}/{action:accept|reject}")
    Api<MatchQueries.Match> reply(Principal user, @PathVariable String id, @PathVariable String action,
                                  @RequestBody(required=false) byte[] body) {
        Problem.require(body == null || body.length == 0);
        return Api.ok(exchange.reply(Long.parseLong(user.getName()), Ids.parse(id), action.equals("accept"))
                .orElseThrow(() -> new Problem(409, "PLAN_EXPIRED", "方案已到期，物品已释放，请刷新")));
    }
}
