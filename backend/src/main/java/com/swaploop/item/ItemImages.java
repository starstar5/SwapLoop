package com.swaploop.item;

import com.swaploop.common.Problem;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import javax.imageio.ImageIO;
import javax.imageio.stream.MemoryCacheImageInputStream;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.*;
import org.springframework.web.multipart.MultipartFile;

@Service
public class ItemImages {
    record Photo(String type, byte[] bytes) {}
    private static final Map<String,String> TYPES = Map.of("jpeg","image/jpeg","png","image/png","webp","image/webp");
    private final ItemMapper db;
    private final ItemService items;
    private final Path root;
    private final org.springframework.jdbc.core.JdbcTemplate sql;
    private final org.mybatis.spring.SqlSessionTemplate session;

    ItemImages(ItemMapper db, ItemService items, org.springframework.jdbc.core.JdbcTemplate sql, org.mybatis.spring.SqlSessionTemplate session, @Value("${swaploop.upload-dir:uploads}") String directory) {
        this.db = db;
        this.items = items;
        this.sql = sql;
        this.session = session;
        this.root = Path.of(directory).toAbsolutePath().normalize();
    }

    private static Problem unsupported() {
        return new Problem(415, "UNSUPPORTED_MEDIA_TYPE", "请上传有效的 JPEG、PNG 或 WebP 图片");
    }

    private static String validate(byte[] bytes) {
        try (var stream = new MemoryCacheImageInputStream(new ByteArrayInputStream(bytes))) {
            var readers = ImageIO.getImageReaders(stream);
            if (!readers.hasNext()) throw unsupported();
            var reader = readers.next();
            try {
                String type = reader.getFormatName().toLowerCase(Locale.ROOT);
                if (!TYPES.containsKey(type)) throw unsupported();
                reader.setInput(stream);
                long pixels = (long) reader.getWidth(0) * reader.getHeight(0);
                if (pixels <= 0 || pixels > 25_000_000) {
                    throw new Problem(413, "FILE_TOO_LARGE", "图片像素总数不能超过 2500 万");
                }
                if (reader.read(0) == null) throw unsupported();
                return type;
            } finally {
                reader.dispose();
            }
        } catch (Problem problem) {
            throw problem;
        } catch (IOException | RuntimeException invalid) {
            throw unsupported();
        }
    }

    @Transactional
    public ItemService.Item upload(long uid, long id, long version, MultipartFile file) {
        Problem.require(version > 0 && file != null && !file.isEmpty());
        var item = items.load(uid, id, true);
        if (!Set.of("AVAILABLE", "OFF_SHELF").contains(item.status())) {
            throw new Problem(409, "ITEM_NOT_EDITABLE", "物品已锁定或交换");
        }
        if (file.getSize() > 5L * 1024 * 1024) throw new Problem(413, "FILE_TOO_LARGE", "图片不能超过 5 MiB");
        if (item.rowVersion() != version) throw conflict();
        int position = db.images(List.of(id)).size() + 1;
        if (position > 5) throw new Problem(409, "IMAGE_LIMIT_REACHED", "每件物品最多五张图片");
        try {
            byte[] bytes = file.getBytes();
            String name = UUID.randomUUID() + "." + validate(bytes);
            // The conditional update serializes uploads and detects a concurrent edit or reservation.
            if (db.bumpVersion(id, uid, version) != 1) throw conflict();
            Files.createDirectories(root);
            Path path = Files.createFile(root.resolve(name));
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override public void afterCompletion(int status) {
                    if (status == STATUS_ROLLED_BACK) {
                        try {
                            Files.deleteIfExists(path);
                        } catch (IOException e) {
                            LoggerFactory.getLogger(ItemImages.class).error("Cannot clean up image {}", name, e);
                        }
                    }
                }
            });
            Files.write(path, bytes);
            db.addImage(id, name, position);
            return items.detail(uid, id);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static Problem conflict() {
        return new Problem(409, "VERSION_CONFLICT", "物品已更新，请刷新");
    }

    @Transactional
    public ItemService.Item arrange(long uid, long id, long version, List<String> order, Long remove) {
        var row = items.load(uid,id,true);
        if (!Set.of("AVAILABLE","OFF_SHELF").contains(row.status()))
            throw new Problem(409,"ITEM_NOT_EDITABLE","物品不可编辑");
        Problem.require(version > 0);
        if (db.bumpVersion(id,uid,version)!=1) throw conflict();
        var current = db.images(List.of(id)).stream().map(ItemMapper.Image::id).toList();
        String removedPath = null;
        List<Long> ids;
        if (remove != null) {
            removedPath=db.imagePath(id,remove);
            if (removedPath==null) throw missing();
            sql.update("DELETE FROM item_image WHERE item_id=? AND id=?",id,remove);
            ids=current.stream().filter(i -> !i.equals(remove)).toList();
        } else {
            Problem.require(order!=null && order.size()==current.size());
            ids=order.stream().map(ItemService::id).toList();
            Problem.require(new HashSet<>(ids).size()==ids.size() && new HashSet<>(ids).equals(new HashSet<>(current)));
        }
        // Delete and reinsert rows in the same transaction to avoid unique sort-order collisions.
        var paths=new HashMap<Long,String>();
        for(long image:ids) paths.put(image,db.imagePath(id,image));
        sql.update("DELETE FROM item_image WHERE item_id=?",id);
        for(int i=0;i<ids.size();i++) sql.update("INSERT INTO item_image(id,item_id,storage_path,sort_order) VALUES(?,?,?,?)",
                ids.get(i),id,paths.get(ids.get(i)),i+1);
        final String cleanup=removedPath;
        if(cleanup!=null) TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override public void afterCommit() {
                try { Files.deleteIfExists(root.resolve(cleanup)); }
                catch(IOException e) { LoggerFactory.getLogger(ItemImages.class).error("Image cleanup failed",e); }
            }
        });
        session.clearCache();
        return items.detail(uid,id);
    }

    @Transactional(readOnly = true)
    public Photo read(long uid, long id, long imageId) {
        items.load(uid, id, false);
        String name = db.imagePath(id, imageId);
        if (name == null || !name.matches("[a-f0-9-]{36}[.](jpeg|png|webp)")) throw missing();
        try {
            var path = root.resolve(name);
            if (!Files.isRegularFile(path, LinkOption.NOFOLLOW_LINKS)) throw missing();
            return new Photo(TYPES.get(name.substring(name.lastIndexOf('.') + 1)), Files.readAllBytes(path));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static Problem missing() {
        return new Problem(404, "NOT_FOUND", "图片不存在");
    }
}
