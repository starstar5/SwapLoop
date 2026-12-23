package com.swaploop.user;

import com.swaploop.common.Problem;
import com.swaploop.user.UserMapper.User;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Locale;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.stereotype.Service;

@Service
record UserService(UserMapper users, BCryptPasswordEncoder passwords, JwtEncoder encoder) {
    record Login(String token, long expiresIn, User user) {}

    private String validate(String name, String password) {
        Problem.require(name != null && name.matches("[a-zA-Z0-9_]{4,32}") && password != null
                && password.codePointCount(0, password.length()) >= 8
                && password.getBytes(StandardCharsets.UTF_8).length <= 72);
        return name.toLowerCase(Locale.ROOT);
    }

    User register(String username, String nickname, String password) {
        String name = validate(username, password);
        Problem.require(nickname != null && !nickname.isBlank() && nickname.strip().length() <= 32);
        try {
            users.create(name, nickname.strip(), passwords.encode(password));
        } catch (DuplicateKeyException e) {
            throw new Problem(409, "USERNAME_TAKEN", "登录名已使用");
        }
        return users.byName(name);
    }

    Login login(String username, String password) {
        String name = validate(username, password);
        String hash = users.hash(name);
        if (hash == null || !passwords.matches(password, hash)) {
            throw new Problem(401, "BAD_CREDENTIALS", "登录名或密码错误");
        }
        User user = users.byName(name);
        var now = Instant.now();
        long ttl = 7200;
        var claims = JwtClaimsSet.builder().subject(user.id()).issuedAt(now).expiresAt(now.plusSeconds(ttl)).build();
        var header = JwsHeader.with(MacAlgorithm.HS256).build();
        return new Login(encoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue(), ttl, user);
    }

    User me(long id) {
        User user = users.byId(id);
        if (user == null) throw new Problem(401, "UNAUTHORIZED", "请重新登录");
        return user;
    }
}
