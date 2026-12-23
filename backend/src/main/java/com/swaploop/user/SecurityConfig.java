package com.swaploop.user;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.nimbusds.jose.jwk.source.ImmutableSecret;
import com.swaploop.common.Api;
import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.*;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.web.*;

@Configuration
class SecurityConfig {
    @Bean
    SecretKey key(@Value("${JWT_SECRET}") String secret) {
        byte[] bytes = secret.getBytes(StandardCharsets.UTF_8);
        if (bytes.length < 32) throw new IllegalArgumentException("JWT_SECRET 至少 32 字节");
        return new SecretKeySpec(bytes, "HmacSHA256");
    }

    @Bean
    JwtEncoder encoder(SecretKey key) {
        return new NimbusJwtEncoder(new ImmutableSecret<>(key));
    }

    @Bean
    JwtDecoder decoder(SecretKey key) {
        var decoder = NimbusJwtDecoder.withSecretKey(key).build();
        decoder.setJwtValidator(new DelegatingOAuth2TokenValidator<>(
                new JwtTimestampValidator(Duration.ZERO),
                new JwtClaimValidator<java.time.Instant>("exp", java.util.Objects::nonNull),
                new JwtClaimValidator<String>("sub", SecurityConfig::validUserId)));
        return decoder;
    }

    private static boolean validUserId(String subject) {
        if (subject == null || !subject.matches("[1-9][0-9]{0,18}")) return false;
        try {
            return Long.parseLong(subject) > 0;
        } catch (NumberFormatException overflow) {
            return false;
        }
    }

    @Bean
    BCryptPasswordEncoder passwords() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    SecurityFilterChain filters(HttpSecurity http, ObjectMapper json) throws Exception {
        AuthenticationEntryPoint denied = (request, response, error) -> {
            response.setStatus(401);
            response.setContentType("application/json;charset=UTF-8");
            json.writeValue(response.getOutputStream(), Api.error("UNAUTHORIZED", "请重新登录"));
        };
        return http.csrf(csrf -> csrf.disable())
                .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(a -> a.requestMatchers("/api/auth/register", "/api/auth/login")
                        .permitAll().anyRequest().authenticated())
                .exceptionHandling(e -> e.authenticationEntryPoint(denied))
                .oauth2ResourceServer(o -> o.authenticationEntryPoint(denied).jwt(j -> {}))
                .build();
    }
}
