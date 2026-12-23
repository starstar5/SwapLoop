package com.swaploop.user;

import com.swaploop.common.Api;
import java.security.Principal;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/auth")
record AuthController(UserService service) {
    record Register(String username, String nickname, String password) {}
    record Credentials(String username, String password) {}

    @PostMapping("/register")
    @ResponseStatus(HttpStatus.CREATED)
    Api<UserMapper.User> register(@RequestBody Register body) {
        return Api.ok(service.register(body.username(), body.nickname(), body.password()));
    }

    @PostMapping("/login")
    Api<UserService.Login> login(@RequestBody Credentials body) {
        return Api.ok(service.login(body.username(), body.password()));
    }

    @GetMapping("/me")
    Api<UserMapper.User> me(Principal principal) {
        return Api.ok(service.me(Long.parseLong(principal.getName())));
    }
}
