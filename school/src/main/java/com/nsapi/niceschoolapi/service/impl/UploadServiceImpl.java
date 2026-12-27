package com.nsapi.niceschoolapi.service.impl;

import com.nsapi.niceschoolapi.service.UploadService;
import org.apache.commons.codec.digest.DigestUtils;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;
import javax.imageio.stream.MemoryCacheImageInputStream;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Iterator;
import java.util.Locale;

@Service
public class UploadServiceImpl implements UploadService {
    private static final int MAX_BYTES = 1024 * 1024;
    private static final int MAX_SIDE = 4096;
    private static final int MAX_PIXELS = 4 * 1024 * 1024;
    private final Path directory;

    public UploadServiceImpl(@Qualifier("avatarUploadDirectory") Path directory) {
        this.directory = directory;
    }

    @Override
    public String upload(MultipartFile file) throws IOException {
        if (file == null || file.isEmpty()) {
            throw new IllegalArgumentException("请选择头像文件");
        }
        if (file.getSize() > MAX_BYTES) {
            throw new IllegalArgumentException("头像不能超过 1 MiB");
        }
        String format = imageFormat(file);
        byte[] bytes = file.getBytes();
        String name = DigestUtils.sha256Hex(bytes) + ("jpeg".equals(format) ? ".jpg" : ".png");
        Path target = directory.resolve(name);
        String url = "/static/upload/" + name;
        if (Files.isRegularFile(target)) {
            return url;
        }
        BufferedImage image = decode(bytes, format);
        Files.createDirectories(directory);
        Path temp = Files.createTempFile(directory, "avatar-", ".part");
        try {
            // Store only decoded pixels. Discard metadata and bytes outside the image.
            try (OutputStream stream = Files.newOutputStream(temp)) {
                if (!ImageIO.write(image, format, stream)) {
                    throw new IOException("无法保存头像");
                }
            }
            try {
                Files.move(temp, target);
            } catch (FileAlreadyExistsException ignored) {
                // An identical upload completed while this file was being encoded.
            }
        } finally {
            Files.deleteIfExists(temp);
        }
        return url;
    }

    private String imageFormat(MultipartFile file) {
        String name = file.getOriginalFilename();
        if (name == null || name.indexOf('/') >= 0 || name.indexOf('\\') >= 0
                || name.indexOf(':') >= 0 || name.chars().anyMatch(Character::isISOControl)) {
            throw new IllegalArgumentException("头像文件名无效");
        }
        int dot = name.lastIndexOf('.');
        String format = dot > 0 ? name.substring(dot + 1).toLowerCase(Locale.ROOT) : "";
        if ("jpg".equals(format)) format = "jpeg";
        if (!("png".equals(format) || "jpeg".equals(format))
                || !("image/" + format).equalsIgnoreCase(file.getContentType())) {
            throw new IllegalArgumentException("请选择 JPEG 或 PNG 图片");
        }
        return format;
    }

    private BufferedImage decode(byte[] bytes, String format) {
        try (ImageInputStream input = new MemoryCacheImageInputStream(new ByteArrayInputStream(bytes))) {
            Iterator<ImageReader> readers = ImageIO.getImageReaders(input);
            if (!readers.hasNext()) {
                throw new IllegalArgumentException("头像图片无效");
            }
            ImageReader reader = readers.next();
            try {
                if (!format.equalsIgnoreCase(reader.getFormatName())) {
                    throw new IllegalArgumentException("文件类型与图片内容不一致");
                }
                reader.setInput(input, true, true);
                int width = reader.getWidth(0);
                int height = reader.getHeight(0);
                if (width <= 0 || height <= 0 || width > MAX_SIDE || height > MAX_SIDE
                        || (long) width * height > MAX_PIXELS) {
                    throw new IllegalArgumentException("头像图片尺寸过大或无效");
                }
                return reader.read(0);
            } finally {
                reader.dispose();
            }
        } catch (IOException e) {
            throw new IllegalArgumentException("无法读取头像图片", e);
        }
    }
}
