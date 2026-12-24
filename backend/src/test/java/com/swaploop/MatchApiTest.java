package com.swaploop;

import com.fasterxml.jackson.databind.*;
import com.swaploop.agent.*;
import com.swaploop.match.ExchangeService;
import com.swaploop.order.OrderService;
import java.time.Duration;
import java.nio.file.*;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.transaction.support.TransactionTemplate;
import java.util.*;
import java.util.concurrent.*;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.*;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {
    "spring.datasource.url=${MATCH_TEST_URL:jdbc:h2:mem:matches;MODE=MySQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1}",
    "spring.datasource.username=${MATCH_TEST_USER:sa}", "spring.datasource.password=${MATCH_TEST_PASSWORD:}",
    "spring.sql.init.encoding=UTF-8", "spring.sql.init.mode=always", "spring.sql.init.schema-locations=file:../database/schema.sql,file:../database/migrations/001_agent_decision.sql,file:../database/migrations/002_social.sql",
    "spring.sql.init.data-locations=file:../database/demo.sql,file:../database/migrations/004_categories.sql", "swaploop.scan-ms=3600000",
    "JWT_SECRET=only-for-local-tests-00000000000000000000"
})
@AutoConfigureMockMvc(print = MockMvcPrint.NONE)
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class MatchApiTest {
    @org.junit.jupiter.api.io.TempDir static Path uploadDir;
    @DynamicPropertySource
    static void directories(DynamicPropertyRegistry properties) {
        properties.add("swaploop.upload-dir", () -> uploadDir.toString());
    }
    @Autowired TransactionTemplate transactions;
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired JdbcTemplate db;
    @Autowired ExchangeService exchange;
    @Autowired OrderService orders;
    @Autowired MatchingAgent agent;

    JsonNode call(MockHttpServletRequestBuilder req, String token, String body, int expected) throws Exception {
        if (token != null) req.header("Authorization", "Bearer " + token);
        if (body != null) req.contentType("application/json").content(body);
        var response = mvc.perform(req).andExpect(status().is(expected)).andReturn().getResponse();
        return json.readTree(response.getContentAsByteArray());
    }

    String login(String name) throws Exception {
        var credentials = Map.of("username", name, "password", "SwapDemo2026!");
        return call(post("/api/auth/login"), null, json.writeValueAsString(credentials), 200).at("/data/token").asText();
    }

    long number(String sql) {
        return db.queryForObject(sql, Long.class);
    }

    void race(Runnable first, Runnable second) throws Exception {
        var pool = Executors.newFixedThreadPool(2);
        var gate = new CyclicBarrier(2);
        try {
            var a = pool.submit(() -> { gate.await(5, TimeUnit.SECONDS); first.run(); return null; });
            var b = pool.submit(() -> { gate.await(5, TimeUnit.SECONDS); second.run(); return null; });
            a.get(15, TimeUnit.SECONDS);
            b.get(15, TimeUnit.SECONDS);
        } finally {
            pool.shutdownNow();
        }
    }

    @Test @Order(9)
    void socialFeaturesRespectMembershipAndVersions() throws Exception {
        String zhang=login("zhang01"),li=login("li02"),chen=login("chen04");
        call(patch("/api/profile"),zhang,"{\"nickname\":\"新昵称\",\"bio\":\"校园交换\"}",200);
        assertThat(call(get("/api/profile"),zhang,null,200).at("/data/bio").asText()).isEqualTo("校园交换");
        long order=number("SELECT id FROM exchange_order WHERE status='PENDING_HANDOVER' LIMIT 1");
        String url="/api/orders/"+order+"/handover";
        var empty=call(get(url),zhang,null,200).get("data");
        assertThat(empty.get("meetingAt").isNull()).isTrue();
        assertThat(empty.get("place").isNull()).isTrue();
        assertThat(empty.get("myAccepted").asBoolean()).isFalse();
        call(get(url),login("wang03"),null,403);
        call(put(url),zhang,json.writeValueAsString(Map.of("place","图书馆","meetingAt",java.time.Instant.now().plusSeconds(7200).toString())),400);
        call(put(url),zhang,"{\"version\":0,\"place\":\"图书馆\",\"meetingAt\":\"+10000-01-01T00:00:00Z\"}",400);
        call(put(url),zhang,"{\"version\":0,\"place\":\"图书馆\",\"meetingAt\":\"invalid\"}",400);
        String body=json.writeValueAsString(Map.of("version",0,"place","图书馆门口","meetingAt",java.time.Instant.now().plusSeconds(7200).toString()));
        var meeting=call(put(url),zhang,body,200).get("data");
        assertThat(meeting.get("meetingAt").asText()).endsWith("Z");
        assertThat(meeting.has("meeting_at")).isFalse();
        call(put(url),li,body,409);
        call(post(url+"/accept"),li,"{\"version\":1}",200);
        call(post(url+"/accept"),li,"{\"version\":1}",200);
        assertThat(call(post(url+"/accept"),chen,"{\"version\":1}",200).at("/data/acceptedCount").asInt()).isEqualTo(3);
        String changed=json.writeValueAsString(Map.of("version",1,"place","食堂","meetingAt",java.time.Instant.now().plusSeconds(10800).toString()));
        assertThat(call(put(url),li,changed,200).at("/data/acceptedCount").asInt()).isOne();
        call(post(url+"/accept"),chen,"{\"version\":1}",409);
        call(post(url+"/accept"),chen,"{}",400);
        race(() -> {
            try { call(post(url+"/accept"),chen,"{\"version\":2}",200); }
            catch(Exception e) { throw new RuntimeException(e); }
        }, () -> {
            try { call(post(url+"/accept"),chen,"{\"version\":2}",200); }
            catch(Exception e) { throw new RuntimeException(e); }
        });
        assertThat(call(get(url),li,null,200).at("/data/acceptedCount").asInt()).isEqualTo(2);
        var inbox=call(get("/api/notifications"),zhang,null,200);
        assertThat(inbox.at("/data/records/0/id").isTextual()).isTrue();
        assertThat(inbox.at("/data/records/0/createdAt").asText()).endsWith("Z");
        assertThat(inbox.at("/data/records/0/readAt").isNull()).isTrue();
        var repeated=call(get("/api/notifications"),zhang,null,200);
        assertThat(repeated.at("/data/total")).isEqualTo(inbox.at("/data/total"));
        String message=inbox.at("/data/records/0/id").asText();
        call(post("/api/notifications/"+message+"/read"),li,null,404);
        call(post("/api/notifications/"+message+"/read"),zhang,null,200);
        var firstRead=call(get("/api/notifications"),zhang,null,200).at("/data/records/0/readAt");
        call(post("/api/notifications/"+message+"/read"),zhang,null,200);
        assertThat(call(get("/api/notifications"),zhang,null,200).at("/data/records/0/readAt")).isEqualTo(firstRead);
        call(post("/api/notifications/"+message+"/read"),zhang,"{}",400);
        var item=call(get("/api/items/110"),zhang,null,200).get("data");
        var urls=item.get("imageUrls");
        var ids=new java.util.ArrayList<String>();
        for(var image:urls)ids.add(image.asText().substring(image.asText().lastIndexOf('/')+1));
        java.util.Collections.reverse(ids);
        long v=item.get("rowVersion").asLong();
        var sorted=call(put("/api/items/110/images"),zhang,json.writeValueAsString(Map.of("rowVersion",v,"imageIds",ids)),200);
        assertThat(sorted.at("/data/imageUrls/0").asText()).endsWith("/"+ids.get(0));
        call(delete("/api/items/110/images/"+ids.get(0)+"?rowVersion="+(v+1)),zhang,null,200);
        call(get("/api/items/110/images/"+ids.get(0)),zhang,null,404);
    }

    @Test @Order(1)
    void rejectionReplacementAndOrder() throws Exception {
        String zhang = login("zhang01"), li = login("li02"), wang = login("wang03"), chen = login("chen04");
        String path = "/api/matches/101";
        call(get(path), chen, null, 403);
        call(get("/api/agent/logs?planId=101"), chen, null, 403);
        call(get("/api/agent/logs?itemId=11"), chen, null, 403);
        var logs = call(get("/api/agent/logs?planId=101&itemId=11&ruleCode=R03"), li, null, 200);
        assertThat(logs.at("/data/records/0/planId").textValue()).isEqualTo("101");
        assertThat(logs.at("/data/records/0/decision").isNull()).isTrue();
        call(get("/api/agent/stats"), null, null, 401);
        var seed = call(get("/api/agent/stats"), zhang, null, 200).get("data");
        assertThat(seed.get("decisionCount").asInt()).isOne();
        assertThat(seed.get("averageSearchMs").isNull()).isTrue();
        assertThat(seed.get("rematchPct").isNull()).isTrue();
        assertThat(seed.get("orderCompletionPct").isNull()).isTrue();
        call(post(path + "/reject"), chen, null, 403);
        call(get("/api/matches?status=INVALID"), chen, null, 400);
        assertThat(call(get("/api/matches"), chen, null, 200).at("/data/total").asInt()).isZero();
        var original = call(get(path), zhang, null, 200).get("data");
        assertThat(original.get("acceptedCount").asInt()).isOne();
        assertThat(original.at("/transfers/0/toUserId").textValue()).isEqualTo("3");
        assertThat(original.at("/transfers/1/toUserId").textValue()).isEqualTo("1");
        assertThat(original.at("/transfers/2/toUserId").textValue()).isEqualTo("2");
        assertThat(call(post(path + "/reject"), li, null, 409).get("code").asText()).isEqualTo("ALREADY_DECIDED");
        call(post("/api/items"), chen, """
                {"title":"备用球拍","valueCents":10800,"categoryId":"3","wishCategoryIds":["1"]}
                """, 201);
        await().atMost(Duration.ofSeconds(8)).until(() -> number("SELECT COUNT(*) FROM agent_log WHERE rule_code='R05' AND item_id=14") == 1);
        call(post(path + "/reject"), wang, null, 200);
        call(post(path + "/reject"), wang, null, 200);
        call(post(path + "/accept"), zhang, null, 409);
        await().atMost(Duration.ofSeconds(8)).until(() -> number("SELECT COUNT(*) FROM match_plan WHERE combination_key='11:1,12:1,14:1'") == 1);
        agent.scan();
        assertThat(number("SELECT COUNT(*) FROM item WHERE id=13 AND status='AVAILABLE'")).isOne();
        assertThat(number("SELECT COUNT(*) FROM match_plan")).isEqualTo(2);
        var next = call(get("/api/matches?status=PENDING&size=1"), chen, null, 200).at("/data/records/0");
        assertThat(next.get("acceptedCount").asInt()).isZero();
        long id = Long.parseLong(next.get("id").textValue());
        var snapshot = call(get("/api/agent/logs?ruleCode=R03&planId=" + id), chen, null, 200)
                .at("/data/records/0/decision");
        assertThat(snapshot.get("poolSize").asInt()).isEqualTo(4);
        assertThat(snapshot.get("tripleCount").asInt()).isOne();
        assertThat(snapshot.get("excludedCycles").asInt()).isOne();
        assertThat(snapshot.get("maxGapPct").asDouble()).isEqualTo(7.41);
        assertThat(snapshot.has("logId")).isFalse();
        call(get("/api/agent/logs?planId=" + id), wang, null, 403);
        var stats = call(get("/api/agent/stats"), chen, null, 200).get("data");
        assertThat(stats.get("totalItems").asInt()).isEqualTo(4);
        assertThat(stats.get("matchedItems").asInt()).isEqualTo(4);
        assertThat(stats.get("triplePlans").asInt()).isEqualTo(2);
        assertThat(stats.get("rematchPct").asDouble()).isEqualTo(100);
        assertThat(stats.get("orderCount").asInt()).isZero();
        assertThat(stats.get("daily").size()).isEqualTo(7);
        assertThat(stats.get("timedSearchCount").asInt()).isEqualTo(2);
        assertThat(stats.at("/waitReasons/0/code").asText()).isEqualTo("NO_CATEGORY");
        assertThat(stats.get("decisionCount").asInt()).isEqualTo(3);
        var both = call(get("/api/matches?size=2"), zhang, null, 200).at("/data/records");
        assertThat(both.size()).isEqualTo(2);
        assertThat(both.at("/0/transfers/2/itemId").textValue()).isEqualTo("14");
        assertThat(both.at("/1/transfers/2/itemId").textValue()).isEqualTo("13");
        assertThat(both.at("/0/acceptedCount").asInt()).isZero();
        assertThat(both.at("/1/acceptedCount").asInt()).isOne();
        assertThat(call(get("/api/matches?page=3&size=1"), zhang, null, 200)
                .at("/data/records").isEmpty()).isTrue();
        String accept = "/api/matches/" + id + "/accept";
        call(post(accept), chen, null, 200);
        assertThat(call(post(accept), chen, null, 200).at("/data/acceptedCount").asInt()).isOne();
        call(post(accept), li, null, 200);
        assertThat(number("SELECT COUNT(*) FROM exchange_order")).isZero();
        race(() -> exchange.reply(1,id,true), () -> exchange.reply(1,id,true));
        var done = call(post(accept), zhang, null, 200).get("data");
        assertThat(done.get("orderId").textValue()).isNotBlank();
        assertThat(done.get("status").asText()).isEqualTo("ACCEPTED");
        assertThat(number("SELECT COUNT(*) FROM exchange_order")).isOne();
        assertThat(number("SELECT COUNT(*) FROM item WHERE locked_plan_id=" + id)).isEqualTo(3);
        assertThat(call(get("/api/agent/logs?itemId=14&ruleCode=R05"), zhang, null, 200)
                .at("/data/total").asInt()).isZero();
        assertThat(call(get("/api/agent/logs?itemId=14&ruleCode=R05"), chen, null, 200)
                .at("/data/total").asInt()).isOne();
    }

    @Test @Order(8)
    void recommendationsArePrivateReadOnlyAndFeasible() throws Exception {
        String owner = login("zhang01"), other = login("li02");
        db.update("""
                INSERT INTO item(id,owner_id,title,category_id,value_cents) VALUES
                (120,1,'键盘',1,1000000),(121,2,'耳机',2,1150000)
                """);
        db.update("INSERT INTO wishlist(item_id,category_id) VALUES (120,2),(121,1)");
        agent.match(new MatchEvent(120L, "PUBLISHED"));
        String endpoint = "/api/agent/recommendations?itemId=";
        call(get(endpoint + "120"), null, null, 401);
        call(get(endpoint + "120"), other, null, 403);
        call(get(endpoint + "11"), owner, null, 409);
        call(get(endpoint + "99999"), owner, null, 404);
        call(get(endpoint + "0"), owner, null, 400);
        var result = call(get(endpoint + "120"), owner, null, 200).get("data");
        assertThat(result.at("/suggestions/0/candidateItemId").asText()).isEqualTo("121");
        assertThat(result.at("/suggestions/0/type").asText()).isEqualTo("ADJUST_VALUE");
        assertThat(result.at("/suggestions/0/suggestedValueCents").asInt()).isEqualTo(1035000);
        assertThat(number("SELECT row_version FROM item WHERE id=120")).isOne();
        assertThat(number("SELECT value_cents FROM item WHERE id=120")).isEqualTo(1000000);
        var wait = call(get("/api/agent/logs?itemId=120&ruleCode=R05"),owner,null,200)
                .at("/data/records/0/decision");
        assertThat(wait.get("reasonCode").asText()).isEqualTo("PRICE_GAP");
        assertThat(wait.get("maxGapPct").isNull()).isTrue();
        call(patch("/api/items/120"),owner,"{\"rowVersion\":1,\"valueCents\":1035000}",200);
        await().atMost(Duration.ofSeconds(8)).until(() ->
                number("SELECT COUNT(*) FROM match_plan WHERE combination_key='120:2,121:1'") == 1);
        var decision = call(get("/api/agent/logs?itemId=120&ruleCode=R02"),owner,null,200)
                .at("/data/records/0/decision");
        assertThat(decision.get("pairCount").asInt()).isPositive();
        assertThat(decision.get("tripleCount").isNull()).isTrue();
        assertThat(decision.get("maxGapPct").asDouble()).isEqualTo(10);
        assertThat(call(get("/api/agent/logs?itemId=120&ruleCode=R05"),owner,null,200)
                .at("/data/records/0/decision")).isEqualTo(wait);
    }

    @Test @Order(2)
    void deadlineWinsOverLastReply() throws Exception {
        String zhang = login("zhang01"), li = login("li02");
        call(post("/api/items"), zhang, """
                {"title":"键盘","valueCents":30000,"categoryId":"1","wishCategoryIds":["2"]}
                """, 201);
        call(post("/api/items"), li, """
                {"title":"耳机","valueCents":30000,"categoryId":"2","wishCategoryIds":["1"]}
                """, 201);
        await().atMost(Duration.ofSeconds(8)).until(() -> number("SELECT COUNT(*) FROM match_plan WHERE member_count=2") == 1);
        long id = number("SELECT id FROM match_plan WHERE member_count=2");
        exchange.reply(1,id,true);
        db.update("UPDATE match_plan SET expires_at=CURRENT_TIMESTAMP(3) WHERE id=?", id);
        race(() -> assertThat(exchange.reply(2,id,true)).isEmpty(), agent::scan);
        var late = call(post("/api/matches/" + id + "/accept"), li, null, 409);
        assertThat(late.get("code").asText()).isEqualTo("PLAN_EXPIRED");
        agent.scan();
        assertThat(number("SELECT COUNT(*) FROM agent_log WHERE rule_code='R08' AND plan_id=" + id)).isOne();
        assertThat(number("SELECT COUNT(*) FROM exchange_order WHERE plan_id=" + id)).isZero();
        assertThat(number("SELECT COUNT(*) FROM item WHERE value_cents=30000 AND status='AVAILABLE'")).isEqualTo(2);
    }

    @Test @Order(3)
    void overlappingCandidatesRollback() throws Exception {
        agent.match(new MatchEvent(null, "RESCAN"));
        db.update("""
                INSERT INTO item(id,owner_id,title,category_id,value_cents) VALUES
                (80,1,'A',1,60000),(81,2,'B',2,60000),(82,3,'C',2,60000)
                """);
        db.update("INSERT INTO wishlist(item_id,category_id) VALUES (80,2),(81,1),(82,1)");
        var pool = exchange.snapshot();
        var offers = pool.offers().stream().filter(o -> o.id() >= 80).sorted(Comparator.comparingLong(Offer::id)).toList();
        var event = new MatchEvent(null,"RESCAN");
        java.util.function.Consumer<Offer> attempt = partner -> {
            try {
                var subset = List.of(offers.get(0),partner);
                var search = new CycleMatcher().inspect(subset, pool.used(), true);
                exchange.create(pool, search, event, System.nanoTime());
            } catch (ExchangeService.StaleCandidate expected) {
                // Another transaction claimed the shared item.
            }
        };
        race(() -> attempt.accept(offers.get(1)), () -> attempt.accept(offers.get(2)));
        assertThat(number("SELECT COUNT(*) FROM match_plan WHERE combination_key LIKE '80:%'")).isOne();
        assertThat(number("SELECT COUNT(*) FROM item WHERE id>=80 AND status='LOCKED'")).isEqualTo(2);
        assertThat(number("SELECT COUNT(*) FROM match_member WHERE give_item_id>=80")).isEqualTo(2);
    }

    private MockHttpServletRequestBuilder upload(long id, int version, byte[] bytes) {
        return multipart("/api/items/" + id + "/images")
                .file(new MockMultipartFile("file", "../../photo.jpg", "image/jpeg", bytes))
                .param("rowVersion", Integer.toString(version));
    }

    @Test @Order(6)
    void imagesValidateContentOwnershipAndVersions() throws Exception {
        String owner = login("zhang01"), other = login("li02");
        db.update("INSERT INTO item(id,owner_id,title,category_id,value_cents) VALUES (110,1,'图片测试',1,800000)");
        db.update("INSERT INTO wishlist(item_id,category_id) VALUES(110,2)");
        var picture = new java.awt.image.BufferedImage(3, 2, java.awt.image.BufferedImage.TYPE_INT_RGB);
        var output = new java.io.ByteArrayOutputStream();
        javax.imageio.ImageIO.write(picture, "png", output);
        byte[] png = output.toByteArray();
        output.reset();
        javax.imageio.ImageIO.write(picture, "jpeg", output);
        byte[] jpeg = output.toByteArray();
        byte[] webp = Base64.getDecoder().decode("UklGRiIAAABXRUJQVlA4IBYAAAAwAQCdASoBAAEADsD+JaQAA3AAAAAA");
        call(upload(110,1,png), other, null, 403);
        call(upload(11,2,png), owner, null, 409);
        call(upload(110,1,new byte[]{1,2,3}), owner, null, 415);
        call(upload(110,1,new byte[5242881]), owner, null, 413);
        call(upload(110,1,png), owner, null, 201);
        call(upload(110,1,png), owner, null, 409);
        call(upload(110,2,jpeg), owner, null, 201);
        var item = call(upload(110,3,webp), owner, null, 201).get("data");
        assertThat(item.get("rowVersion").asInt()).isEqualTo(4);
        assertThat(item.get("imageUrls").size()).isEqualTo(3);
        var types = List.of("image/png","image/jpeg","image/webp");
        var contents = List.of(png,jpeg,webp);
        for (int i=0; i<3; i++) {
            String url = item.get("imageUrls").get(i).asText();
            var response = mvc.perform(get(url).header("Authorization","Bearer " + other))
                    .andExpect(status().isOk()).andReturn().getResponse();
            assertThat(response.getContentType()).isEqualTo(types.get(i));
            assertThat(response.getContentAsByteArray()).isEqualTo(contents.get(i));
        }
        call(patch("/api/items/110"), owner, "{\"rowVersion\":4,\"status\":\"OFF_SHELF\"}", 200);
        call(get(item.at("/imageUrls/0").asText()), other, null, 403);
        call(upload(110,5,png), owner, null, 201);
        call(upload(110,6,png), owner, null, 201);
        call(upload(110,7,png), owner, null, 409);
        assertThat(number("SELECT content_version FROM item WHERE id=110")).isOne();
        assertThat(number("SELECT COUNT(*) FROM item_image WHERE item_id=110")).isEqualTo(5);
    }

    @Test @Order(7)
    void rolledBackUploadRemovesOnlyItsFile() throws Exception {
        db.update("INSERT INTO item(id,owner_id,title,category_id,value_cents) VALUES (111,1,'回滚测试',1,900000)");
        db.update("INSERT INTO wishlist(item_id,category_id) VALUES(111,2)");
        String owner = login("zhang01");
        byte[] webp = Base64.getDecoder().decode("UklGRiIAAABXRUJQVlA4IBYAAAAwAQCdASoBAAEADsD+JaQAA3AAAAAA");
        long count;
        try (var before = Files.list(uploadDir)) { count = before.count(); }
        transactions.executeWithoutResult(tx -> {
            try {
                call(upload(111,1,webp), owner, null, 201);
                assertThat(number("SELECT COUNT(*) FROM item_image WHERE item_id=111")).isOne();
                tx.setRollbackOnly();
            } catch (Exception e) { throw new IllegalStateException(e); }
        });
        assertThat(number("SELECT COUNT(*) FROM item_image WHERE item_id=111")).isZero();
        assertThat(number("SELECT row_version FROM item WHERE id=111")).isOne();
        try (var after = Files.list(uploadDir)) { assertThat(after.count()).isEqualTo(count); }
    }

    @Test @Order(5)
    void receiptsArePersonalAtomicAndIdempotent() throws Exception {
        db.update("""
                INSERT INTO item(id,owner_id,title,category_id,value_cents) VALUES
                (95,1,'甲',1,150000),(96,2,'乙',2,150000),(97,3,'丙',3,150000)
                """);
        db.update("INSERT INTO wishlist(item_id,category_id) VALUES (95,2),(96,3),(97,1)");
        agent.scan();
        long plan = number("SELECT id FROM match_plan WHERE combination_key='95:1,96:1,97:1'");
        for (int uid=1; uid<=3; uid++) exchange.reply(uid, plan, true);
        long id = number("SELECT id FROM exchange_order WHERE plan_id=" + plan);
        String path = "/api/orders/" + id;
        String zhang = login("zhang01"), chen = login("chen04");
        call(get(path), null, null, 401);
        call(get(path), chen, null, 403);
        call(post(path + "/receive"), chen, null, 403);
        call(post(path + "/receive"), zhang, "{\"userId\":\"2\"}", 400);
        call(get("/api/orders?status=UNKNOWN"), zhang, null, 400);
        call(get("/api/orders?size=101"), zhang, null, 400);
        call(get("/api/orders/9999999"), zhang, null, 404);
        var pending = call(get("/api/orders?status=PENDING_HANDOVER&size=1"), zhang, null, 200);
        assertThat(pending.at("/data/records/0/id").textValue()).isEqualTo(Long.toString(id));
        assertThat(pending.at("/data/records/0/myReceived").asBoolean()).isFalse();
        assertThat(call(get("/api/orders?page=99999"), zhang, null, 200).at("/data/records").isEmpty()).isTrue();
        race(() -> orders.receive(1,id), () -> orders.receive(1,id));
        var first = call(post(path + "/receive"), zhang, null, 200).get("data");
        assertThat(first.get("receivedCount").asInt()).isOne();
        assertThat(first.get("myReceived").asBoolean()).isTrue();
        assertThat(first.get("completedAt").isNull()).isTrue();
        assertThat(orders.detail(2,id).myReceived()).isFalse();
        assertThat(number("SELECT COUNT(*) FROM item WHERE locked_plan_id=" + plan)).isEqualTo(3);
        var timestamp = db.queryForObject("SELECT received_at FROM match_member WHERE plan_id=? AND user_id=1",
                java.time.LocalDateTime.class, plan);
        db.update("UPDATE item SET status='AVAILABLE',locked_plan_id=NULL WHERE id=97");
        org.junit.jupiter.api.Assertions.assertThrows(IllegalStateException.class, () -> orders.receive(2,id));
        assertThat(orders.detail(2,id).receivedCount()).isOne();
        db.update("UPDATE item SET status='LOCKED',locked_plan_id=? WHERE id=97", plan);
        race(() -> orders.receive(2,id), () -> orders.receive(3,id));
        var done = call(get(path), zhang, null, 200).get("data");
        assertThat(done.get("status").asText()).isEqualTo("COMPLETED");
        assertThat(done.get("receivedCount").asInt()).isEqualTo(3);
        assertThat(done.get("completedAt").textValue()).isNotBlank();
        assertThat(call(post(path + "/receive"), zhang, null, 200).get("data")).isEqualTo(done);
        assertThat(db.queryForObject("SELECT received_at FROM match_member WHERE plan_id=? AND user_id=1",
                java.time.LocalDateTime.class, plan)).isEqualTo(timestamp);
        assertThat(number("SELECT COUNT(*) FROM item WHERE id IN (95,96,97) AND status='EXCHANGED' AND locked_plan_id IS NULL AND row_version=3")).isEqualTo(3);
        assertThat(number("SELECT COUNT(*) FROM agent_log WHERE action='COMPLETE' AND plan_id=" + plan)).isOne();
        assertThat(number("SELECT COUNT(*) FROM agent_log WHERE action='RECEIVE' AND plan_id=" + plan)).isEqualTo(2);
    }

    @Test @Order(4)
    void relistDoesNotResetExclusionAndLateReplyCommitsRelease() throws Exception {
        String owner = login("zhang01");
        db.update("""
                INSERT INTO item(id,owner_id,title,category_id,value_cents) VALUES
                (90,1,'键盘',1,90000),(91,2,'耳机',2,90000)
                """);
        db.update("INSERT INTO wishlist(item_id,category_id) VALUES (90,2),(91,1)");
        agent.scan();
        long first = number("SELECT id FROM match_plan WHERE combination_key='90:1,91:1'");
        exchange.reply(1, first, false);
        String path = "/api/items/90";
        call(patch(path), owner, "{\"rowVersion\":3,\"status\":\"OFF_SHELF\"}", 200);
        call(patch(path), owner, "{\"rowVersion\":4,\"status\":\"AVAILABLE\"}", 200);
        await().atMost(Duration.ofSeconds(8)).until(() ->
                number("SELECT COUNT(*) FROM agent_log WHERE item_id=90 AND event_type='RELISTED' AND rule_code='R05'") == 1);
        call(patch(path), owner, "{\"rowVersion\":5,\"title\":\"新版键盘\"}", 200);
        await().atMost(Duration.ofSeconds(8)).until(() ->
                number("SELECT COUNT(*) FROM match_plan WHERE combination_key='90:2,91:1'") == 1);
        long plan = number("SELECT id FROM match_plan WHERE combination_key='90:2,91:1'");
        db.update("UPDATE match_plan SET expires_at=CURRENT_TIMESTAMP(3) WHERE id=?", plan);
        call(post("/api/matches/" + plan + "/accept"), owner, null, 409);
        assertThat(number("SELECT COUNT(*) FROM item WHERE id IN (90,91) AND status='AVAILABLE'")).isEqualTo(2);
        assertThat(number("SELECT COUNT(*) FROM match_plan WHERE id=" + plan + " AND status='EXPIRED'")).isOne();
    }
}
