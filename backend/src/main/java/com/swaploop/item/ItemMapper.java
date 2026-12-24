package com.swaploop.item;

import java.time.LocalDateTime;
import java.util.List;
import org.apache.ibatis.annotations.*;

@Mapper
interface ItemMapper {
    record Category(String id, String name, String parentId) {}
    record Row(long id, long ownerId, String ownerNickname, String title, String description,
               long categoryId, int valueCents, String status, long rowVersion, LocalDateTime listedAt) {}
    record Wish(long itemId, long categoryId) {}
    record Image(long itemId, long id) {}
    record Filter(Long owner, String status, String keyword, Long category, boolean wish) {}

    String SELECT = """
            SELECT i.id,i.owner_id,u.nickname AS owner_nickname,i.title,i.description,
                   i.category_id,i.value_cents,i.status,i.row_version,i.listed_at
            FROM item i JOIN sys_user u ON i.owner_id=u.id
            """;
    String FILTER = """
            WHERE (#{f.owner} IS NULL OR i.owner_id=#{f.owner})
              AND (#{f.status} IS NULL OR i.status=#{f.status})
              AND (#{f.category} IS NULL
                OR (#{f.wish}=FALSE AND (i.category_id=#{f.category} OR EXISTS (
                    SELECT 1 FROM category_link c WHERE c.child_id=i.category_id AND c.parent_id=#{f.category})))
                OR (#{f.wish}=TRUE AND EXISTS (
                    SELECT 1 FROM wishlist w WHERE w.item_id=i.id AND (w.category_id=#{f.category}
                    OR EXISTS (SELECT 1 FROM category_link c WHERE
                        (c.child_id=w.category_id AND c.parent_id=#{f.category})
                        OR (c.parent_id=w.category_id AND c.child_id=#{f.category}))))))
              AND LOCATE(#{f.keyword},i.title)>0
            """;

    @Select("""
            SELECT c.id,c.name,l.parent_id FROM item_category c
            LEFT JOIN category_link l ON l.child_id=c.id
            ORDER BY c.sort_order,c.id
            """)
    List<Category> categories();

    @Select(SELECT + "WHERE i.id=#{id}")
    Row find(long id);

    @Select("SELECT COUNT(*) FROM item i " + FILTER)
    long count(@Param("f") Filter f);

    @Select(SELECT + FILTER + "ORDER BY i.id DESC LIMIT #{size} OFFSET #{offset}")
    List<Row> page(Filter f, int size, long offset);

    @Select("""
            <script>SELECT item_id,category_id FROM wishlist WHERE item_id IN
            <foreach collection="ids" item="id" open="(" close=")" separator=",">#{id}</foreach>
            ORDER BY category_id</script>
            """)
    List<Wish> wishes(@Param("ids") List<Long> ids);

    @Select("""
            <script>SELECT item_id,id FROM item_image WHERE item_id IN
            <foreach collection="ids" item="id" open="(" close=")" separator=",">#{id}</foreach>
            ORDER BY item_id,sort_order</script>
            """)
    List<Image> images(@Param("ids") List<Long> ids);

    @Select("SELECT storage_path FROM item_image WHERE item_id=#{item} AND id=#{image}")
    String imagePath(long item, long image);

    @Update("""
            UPDATE item SET row_version=row_version+1
            WHERE id=#{id} AND owner_id=#{uid} AND row_version=#{version} AND status IN ('AVAILABLE','OFF_SHELF')
            """)
    int bumpVersion(long id, long uid, long version);

    @Insert("INSERT INTO item_image(item_id,storage_path,sort_order) VALUES(#{id},#{path},#{position})")
    void addImage(long id, String path, int position);

    @Insert("""
            INSERT INTO item(owner_id,title,description,category_id,value_cents)
            VALUES(#{owner},#{c.title},#{c.description},#{c.category},#{c.value})
            """)
    void insert(long owner, ItemService.Content c);

    @Select("SELECT LAST_INSERT_ID()")
    long newId();

    @Update("""
            UPDATE item SET title=#{c.title},description=#{c.description},category_id=#{c.category},
                value_cents=#{c.value},content_version=content_version+#{delta},
                row_version=row_version+1,status=#{status},
                listed_at=CASE WHEN #{relist} THEN CURRENT_TIMESTAMP(3) ELSE listed_at END
            WHERE id=#{row.id} AND owner_id=#{row.ownerId} AND row_version=#{row.rowVersion}
              AND status IN ('AVAILABLE','OFF_SHELF')
            """)
    int update(Row row, ItemService.Content c, int delta, String status, boolean relist);

    @Delete("DELETE FROM wishlist WHERE item_id=#{id}")
    void clear(long id);

    @Insert("INSERT INTO wishlist(item_id,category_id) VALUES(#{id},#{category})")
    void wish(long id, long category);
}
