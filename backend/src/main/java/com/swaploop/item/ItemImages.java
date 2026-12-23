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

    ItemImages(ItemMapper db, ItemService items, @Value("${swaploop.upload-dir:uploads}") String directory) {
        this.db = db;
        this.items = items;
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
