package com.swaploop.item;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.swaploop.common.Problem;
import com.swaploop.agent.MatchEvent;
import org.springframework.context.ApplicationEventPublisher;
import com.swaploop.item.ItemMapper.*;
import java.time.*;
import java.util.*;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import static com.swaploop.common.Problem.require;

@Service
@Transactional(readOnly = true)
public class ItemService {
    private static final Set<String> FIELDS = Set.of("title","description","valueCents","categoryId","wishCategoryIds");
    private static final Set<String> EDITABLE = Set.of("AVAILABLE","OFF_SHELF");
    private final ItemMapper db;

    private final ApplicationEventPublisher events;

    ItemService(ItemMapper db, ApplicationEventPublisher events) {
        this.db = db;
        this.events = events;
    }

    record Content(String title, String description, long category, int value, List<Long> wishes) {}
    record Item(String id, String ownerId, String ownerNickname, String title, String description,
                String categoryId, int valueCents, List<String> wishCategoryIds, List<String> imageUrls,
                String status, long rowVersion, Instant listedAt) {}
    record Page(List<Item> records, long total, int page, int size) {}

    static long id(String text) {
        return com.swaploop.common.Ids.parse(text);
    }

    List<Category> categories() {
        return db.categories();
    }

    Page page(long uid, String scope, String status, String category, String categoryScope, String keyword, int page, int size) {
        boolean hall = scope.equals("hall");
        require(hall || scope.equals("mine"));
        require(page >= 1 && size >= 1 && size <= 100 && keyword.strip().length() <= 80);
        require(status == null || EDITABLE.contains(status) || Set.of("LOCKED","EXCHANGED").contains(status));
        require(!hall || status == null || status.equals("AVAILABLE"));
        require(Set.of("item", "wish").contains(categoryScope));
        Filter filter = new Filter(hall ? null : uid, hall ? "AVAILABLE" : status,
                keyword.strip(), category == null ? null : id(category), categoryScope.equals("wish"));
        var rows = db.page(filter, size, (page - 1L) * size);
        return new Page(views(rows), db.count(filter), page, size);
    }

    private List<Item> views(List<Row> rows) {
        if (rows.isEmpty()) return List.of();
        var ids = rows.stream().map(Row::id).toList();
        var images = db.images(ids).stream().collect(Collectors.groupingBy(Image::itemId,
                Collectors.mapping(i -> "/api/items/" + i.itemId() + "/images/" + i.id(), Collectors.toList())));
        var wishes = db.wishes(ids).stream().collect(
                Collectors.groupingBy(Wish::itemId, Collectors.mapping(w -> Long.toString(w.categoryId()), Collectors.toList())));
        return rows.stream().map(r -> new Item(Long.toString(r.id()), Long.toString(r.ownerId()),
                r.ownerNickname(), r.title(), r.description(), Long.toString(r.categoryId()), r.valueCents(),
                wishes.get(r.id()), images.getOrDefault(r.id(), List.of()), r.status(), r.rowVersion(),
                r.listedAt().toInstant(ZoneOffset.UTC))).toList();
    }

    Row load(long uid, long id, boolean writing) {
        Row row = db.find(id);
        if (row == null) throw new Problem(404, "NOT_FOUND", "物品不存在");
        if (row.ownerId() != uid && (writing || !row.status().equals("AVAILABLE"))) {
            throw new Problem(403, "FORBIDDEN", "无权访问该物品");
        }
        return row;
    }

    Item detail(long uid, long id) {
        return views(List.of(load(uid, id, false))).get(0);
    }

    private Content parse(JsonNode body, Content old) {
        require(body.isObject() && !body.isEmpty());
        body.fields().forEachRemaining(e -> require(FIELDS.contains(e.getKey()) && !e.getValue().isNull()));
        boolean create = old == null;
        String title = create || body.has("title") ? body.path("title").textValue() : old.title();
        String description = body.has("description") ? body.get("description").textValue() : create ? "" : old.description();
        require(title != null && !title.isBlank() && title.strip().length() <= 80);
        require(description != null && description.length() <= 1000);
        JsonNode cents = body.path("valueCents");
        if (create || body.has("valueCents")) require(cents.isIntegralNumber() && cents.canConvertToInt());
        int value = cents.isMissingNode() ? old.value() : cents.intValue();
        require(value >= 1 && value <= 100000000);
        long category = create || body.has("categoryId") ? id(body.path("categoryId").textValue()) : old.category();
        var categories = db.categories();
        var valid = categories.stream().map(c -> id(c.id())).collect(Collectors.toSet());
        var parents = categories.stream().filter(c -> c.parentId() != null)
                .collect(Collectors.toMap(c -> id(c.id()), c -> id(c.parentId())));
        require(valid.contains(category) && !parents.containsValue(category));
        List<Long> wishes;
        if (create || body.has("wishCategoryIds")) {
            var ids = body.path("wishCategoryIds");
            require(ids.isArray() && !ids.isEmpty() && ids.size() <= valid.size());
            var selected = new TreeSet<Long>();
            for (var node : ids) {
                long wish = id(node.textValue());
                require(valid.contains(wish) && selected.add(wish));
            }
            selected.removeIf(child -> parents.containsKey(child) && selected.contains(parents.get(child)));
            wishes = List.copyOf(selected);
        } else {
            wishes = old.wishes();
        }
        return new Content(title.strip(), description, category, value, wishes);
    }

    @Transactional
    Item create(long uid, JsonNode body) {
        Content content = parse(body, null);
        db.insert(uid, content);
        long id = db.newId();
        content.wishes().forEach(category -> db.wish(id, category));
        events.publishEvent(new MatchEvent(id, "PUBLISHED"));
        return detail(uid, id);
    }

    @Transactional
    Item edit(long uid, long id, JsonNode body) {
        var version = body.path("rowVersion");
        require(version.isIntegralNumber() && version.canConvertToLong() && version.longValue() > 0);
        Row row = load(uid, id, true);
        if (!EDITABLE.contains(row.status())) throw new Problem(409, "ITEM_NOT_EDITABLE", "物品已锁定或交换");
        if (version.longValue() != row.rowVersion()) throw conflict();
        var wishes = db.wishes(List.of(id)).stream().map(Wish::categoryId).toList();
        Content before = new Content(row.title(), row.description(), row.categoryId(), row.valueCents(), wishes);
        Content after = before;
        String status = row.status();
        if (body.has("status")) {
            status = body.get("status").textValue();
            require(body.size() == 2 && status != null && EDITABLE.contains(status) && !status.equals(row.status()));
        } else {
            ObjectNode fields = body.deepCopy();
            fields.remove("rowVersion");
            after = parse(fields, before);
        }
        boolean relist = !status.equals(row.status()) && status.equals("AVAILABLE");
        if (db.update(row, after, before.equals(after) ? 0 : 1, status, relist) != 1) throw conflict();
        if (!wishes.equals(after.wishes())) {
            db.clear(id);
            after.wishes().forEach(category -> db.wish(id, category));
        }
        if (relist || (status.equals("AVAILABLE") && !before.equals(after))) {
            events.publishEvent(new MatchEvent(id, relist ? "RELISTED" : "UPDATED"));
        }
        return detail(uid, id);
    }

    private Problem conflict() {
        return new Problem(409, "VERSION_CONFLICT", "物品已更新，请刷新");
    }
}
