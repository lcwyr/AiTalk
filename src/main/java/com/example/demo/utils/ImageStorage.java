package com.example.demo.utils;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.util.MimeType;
import org.springframework.util.MimeTypeUtils;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

/**
 * 聊天图片的本地存储：图片存磁盘，数据库只保存可访问的相对路径
 */
@Component
public class ImageStorage {

    /** 前端访问图片的路径前缀（由 WebConfig 映射为静态资源，不经过 JWT 拦截） */
    public static final String URL_PREFIX = "/uploads/";

    /** 允许的图片后缀 */
    private static final Set<String> ALLOWED_EXTENSIONS = Set.of("jpg", "jpeg", "png", "gif", "webp");

    /** 单张图片最大 10MB */
    private static final long MAX_IMAGE_SIZE = 10 * 1024 * 1024;

    private static final DateTimeFormatter DATE_DIR_FORMAT = DateTimeFormatter.ofPattern("yyyyMMdd");

    private static final Logger log = LoggerFactory.getLogger(ImageStorage.class);

    private final Path rootDir;

    public ImageStorage(@Value("${app.upload.dir:uploads}") String uploadDir) throws IOException {
        // 统一转成绝对路径，避免受启动目录变化影响
        this.rootDir = Paths.get(uploadDir).toAbsolutePath().normalize();
        Files.createDirectories(rootDir);
    }

    public Path getRootDir() {
        return rootDir;
    }

    /**
     * 保存上传的图片，返回形如 /uploads/20261219/xxx.jpg 的相对路径
     */
    public String save(MultipartFile file) throws IOException {
        if (file == null || file.isEmpty()) {
            throw new IllegalArgumentException("图片文件为空");
        }
        if (file.getSize() > MAX_IMAGE_SIZE) {
            throw new IllegalArgumentException("单张图片不能超过 10MB");
        }

        String contentType = file.getContentType();
        if (contentType == null || !contentType.toLowerCase(Locale.ROOT).startsWith("image/")) {
            throw new IllegalArgumentException("只支持上传图片文件");
        }

        String extension = resolveExtension(file.getOriginalFilename(), contentType);
        String dateDir = LocalDate.now().format(DATE_DIR_FORMAT);
        Path targetDir = rootDir.resolve(dateDir);
        Files.createDirectories(targetDir);

        String fileName = UUID.randomUUID().toString().replace("-", "") + "." + extension;
        Path target = targetDir.resolve(fileName);
        try (InputStream in = file.getInputStream()) {
            Files.copy(in, target);
        }

        log.info("图片保存成功：{}（{} 字节）", target, file.getSize());
        return URL_PREFIX + dateDir + "/" + fileName;
    }

    /**
     * 读取图片内容；仅允许读取上传目录内的文件，防止路径穿越
     */
    public byte[] read(String url) throws IOException {
        return Files.readAllBytes(resolve(url));
    }

    /**
     * 把访问路径解析为磁盘文件
     */
    public Path resolve(String url) {
        if (url == null || !url.startsWith(URL_PREFIX)) {
            throw new IllegalArgumentException("非法的图片地址：" + url);
        }

        String relative = url.substring(URL_PREFIX.length()).replace('\\', '/');
        Path target = rootDir.resolve(relative).normalize();

        if (!target.startsWith(rootDir) || !Files.isRegularFile(target)) {
            throw new IllegalArgumentException("图片不存在：" + url);
        }
        return target;
    }

    /**
     * 判断图片是否还在磁盘上（历史图片可能已被清理）
     */
    public boolean exists(String url) {
        try {
            resolve(url);
            return true;
        } catch (IllegalArgumentException e) {
            return false;
        }
    }

    /**
     * 根据访问路径推断 MIME 类型，供多模态模型使用
     */
    public static MimeType mimeTypeOf(String url) {
        String lower = url == null ? "" : url.toLowerCase(Locale.ROOT);
        if (lower.endsWith(".png")) {
            return MimeTypeUtils.IMAGE_PNG;
        }
        if (lower.endsWith(".gif")) {
            return MimeTypeUtils.IMAGE_GIF;
        }
        if (lower.endsWith(".webp")) {
            return new MimeType("image", "webp");
        }
        return MimeTypeUtils.IMAGE_JPEG;
    }

    /**
     * 优先用原始文件后缀，不可靠时回退到 Content-Type
     */
    private String resolveExtension(String originalFilename, String contentType) {
        String extension = "";
        if (originalFilename != null && originalFilename.contains(".")) {
            extension = originalFilename.substring(originalFilename.lastIndexOf('.') + 1).toLowerCase(Locale.ROOT);
        }

        if (!ALLOWED_EXTENSIONS.contains(extension)) {
            extension = contentType.substring("image/".length()).toLowerCase(Locale.ROOT);
        }

        if ("jpeg".equals(extension)) {
            return "jpg";
        }
        if (!ALLOWED_EXTENSIONS.contains(extension)) {
            throw new IllegalArgumentException("不支持的图片格式，仅支持 jpg / png / gif / webp");
        }
        return extension;
    }
}
