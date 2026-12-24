package com.swaploop;

import com.fasterxml.jackson.databind.*;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = {
    "spring.datasource.url=jdbc:h2:mem:api;MODE=MySQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1",
    "spring.datasource.username=sa", "spring.datasource.password=",
    "spring.sql.init.encoding=UTF-8", "spring.sql.init.mode=always", "spring.sql.init.schema-locations=file:../database/schema.sql,file:../database/migrations/001_agent_decision.sql,file:../database/migrations/002_social.sql",
    "spring.sql.init.data-locations=file:../database/demo.sql,file:../database/migrations/004_categories.sql",
    "JWT_SECRET=only-for-local-tests-00000000000000000000"
})
@AutoConfigureMockMvc(printOnlyOnFailure = false, print = org.springframework.boot.test.autoconfigure.web.servlet.MockMvcPrint.NONE)
class ApiTest {
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired JdbcTemplate db;
    @Autowired JwtEncoder encoder;
    @Autowired RequestMappingHandlerMapping mappings;

    JsonNode call(MockHttpServletRequestBuilder req, String token, String body, int status) throws Exception {
        if (token != null) req.header("Authorization", "Bearer " + token);
        if (body != null) req.contentType("application/json").content(body);
        var response = mvc.perform(req).andExpect(status().is(status)).andReturn().getResponse();
        return json.readTree(response.getContentAsByteArray());
    }

    String login(String name) throws Exception {
        return call(post("/api/auth/login"), null,
                "{\"username\":\"" + name + "\",\"password\":\"SwapDemo2026!\"}", 200)
                .at("/data/token").asText();
    }

    @Test
    void tokensRequireUserIdAndExpiry() throws Exception {
        var header = JwsHeader.with(MacAlgorithm.HS256).build();
        var now = java.time.Instant.now();
        for (var claims : java.util.List.of(
                JwtClaimsSet.builder().subject("1").issuedAt(now).build(),
                JwtClaimsSet.builder().subject("invalid").expiresAt(now.plusSeconds(60)).build(),
                JwtClaimsSet.builder().subject("1").expiresAt(now.minusSeconds(60)).build())) {
            String token = encoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue();
            call(get("/api/auth/me"), token, null, 401);
        }
    }

    @Test
    void documentedOperationsMatchRegisteredRoutes() throws Exception {
        var spec = json.readTree(new java.io.File("../docs/openapi.json"));
        var documented = new java.util.TreeSet<String>();
        spec.path("paths").fields().forEachRemaining(path -> path.getValue().fieldNames().forEachRemaining(method ->
                documented.add(method.toUpperCase(java.util.Locale.ROOT) + " " + path.getKey())));
        var registered = new java.util.TreeSet<String>();
        mappings.getHandlerMethods().keySet().forEach(mapping -> mapping.getPatternValues().stream()
                .filter(path -> path.startsWith("/api/")).forEach(path -> {
                    for (var method : mapping.getMethodsCondition().getMethods()) {
                        for (String action : java.util.List.of("accept","reject")) {
                            registered.add(method + " " + path.replace("{action:accept|reject}", action));
                        }
                    }
                }));
        assertThat(documented).isEqualTo(registered);
    }

    @Test
    void wrongHttpMethodIsNotServerFailure() throws Exception {
        assertThat(call(delete("/api/items/11"), login("zhang01"), null, 405)
                .get("code").asText()).isEqualTo("METHOD_NOT_ALLOWED");
    }

    @Test
    void rejectReplyPayloadBeforeRecordingDecision() throws Exception {
        call(post("/api/matches/101/accept"), login("zhang01"), "{\"userId\":\"3\"}", 400);
        assertThat(db.queryForObject("SELECT decision FROM match_member WHERE user_id=1 AND plan_id=101",
                String.class)).isEqualTo("WAITING");
    }

    @Test
    void idsMustBeCanonicalAcrossEndpoints() throws Exception {
        String token = login("zhang01");
        call(get("/api/matches/0101"), token, null, 400);
        call(get("/api/orders/0x10"), token, null, 400);
        call(get("/api/agent/logs?itemId="), token, null, 400);
    }

    @Test
    void rejectAmbiguousJson() throws Exception {
        call(post("/api/auth/login"), null, "{\"username\":\"li02\",\"username\":\"zhang01\",\"password\":\"SwapDemo2026!\"}", 400);
        call(post("/api/auth/login"), null, "{\"username\":\"zhang01\",\"password\":\"SwapDemo2026!\"} {}", 400);
        call(post("/api/auth/login"), null, "{\"username\":12345,\"password\":12345678}", 400);
    }

    @Test
    void accounts() throws Exception {
        String body = """
                {"username":"Test01","nickname":" 测试 ","password":"SwapDemo2026!"}
                """;
        var result = call(post("/api/auth/register"), null, body, 201);
        assertThat(result.at("/data/username").asText()).isEqualTo("test01");
        assertThat(result.get("data").size()).isEqualTo(3);
        call(post("/api/auth/register"), null, body.toLowerCase(), 409);
        call(post("/api/auth/login"), null, "{\"username\":\"test01\",\"password\":\"wrongpass\"}", 401);
        call(get("/api/auth/me"), null, null, 401);
        call(get("/api/auth/me"), "broken", null, 401);
        assertThat(call(get("/api/auth/me"), login("TEST01"), null, 200).at("/data/nickname").asText()).isEqualTo("测试");
    }

    @Test
    void seedPermissions() throws Exception {
        String zhang = login("zhang01");
        call(get("/api/items/11"), login("li02"), null, 403);
        call(patch("/api/items/11"), zhang, "{\"rowVersion\":2,\"title\":\"改名\"}", 409);
        var mine = call(get("/api/items?scope=mine&status=LOCKED"), zhang, null, 200);
        assertThat(mine.at("/data/records/0/id").textValue()).isEqualTo("11");
        call(get("/api/items?status=LOCKED"), zhang, null, 400);
        var categories = call(get("/api/categories"), zhang, null, 200).get("data");
        assertThat(categories.size()).isEqualTo(46);
        String electronics = db.queryForObject("SELECT id FROM item_category WHERE name='数码电子'", String.class);
        String sports = db.queryForObject("SELECT id FROM item_category WHERE name='运动户外'", String.class);
        assertThat(call(get("/api/items?scope=mine&categoryId=" + electronics), zhang, null, 200)
                .at("/data/records/0/id").asText()).isEqualTo("11");
        assertThat(call(get("/api/items?scope=mine&categoryScope=wish&categoryId=" + electronics), zhang, null, 200)
                .at("/data/total").asInt()).isOne();
        assertThat(call(get("/api/items?scope=mine&categoryScope=wish&categoryId=" + sports), zhang, null, 200)
                .at("/data/total").asInt()).isZero();
        call(get("/api/items?categoryScope=invalid"), zhang, null, 400);
    }

    @Test
    void publishEditAndRelist() throws Exception {
        String token = login("chen04");
        String other = login("wang03");
        String item = """
                {"title":"备用球拍","valueCents":10800,"categoryId":"3","wishCategoryIds":["1"]}
                """;
        call(post("/api/items"), token, item.replace("[\"1\"]","[]"), 400);
        call(post("/api/items"), token, item.replace("10800","1.5"), 400);
        var created = call(post("/api/items"), token, item, 201);
        String path = "/api/items/" + created.at("/data/id").textValue();
        assertThat(path).isEqualTo("/api/items/14");
        assertThat(created.at("/data/ownerId").textValue()).isEqualTo("4");
        assertThat(call(get("/api/items?keyword=球拍&categoryId=3"), other, null, 200).at("/data/total").asInt()).isOne();
        String edit = "{\"rowVersion\":1,\"wishCategoryIds\":[\"1\",\"2\"]}";
        call(patch(path), other, edit, 403);
        assertThat(call(patch(path), token, edit, 200).at("/data/wishCategoryIds").size()).isEqualTo(2);
        call(patch(path), token, edit, 409);
        call(patch(path), token, "{\"rowVersion\":2,\"status\":\"OFF_SHELF\"}", 200);
        call(get(path), other, null, 403);
        call(patch(path), token, "{\"rowVersion\":3,\"status\":\"AVAILABLE\"}", 200);
        call(get(path), other, null, 200);
        assertThat(db.queryForObject("SELECT content_version FROM item WHERE id=14", Integer.class)).isEqualTo(2);
    }
}
