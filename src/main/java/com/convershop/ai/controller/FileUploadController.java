package com.convershop.ai.controller;

import com.convershop.ai.dto.Result;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.*;

/**
 * 图片上传控制器
 */
@Slf4j
@RestController
@RequestMapping("/upload")
public class FileUploadController {

    // 使用绝对路径，避免 Tomcat 临时目录问题
    private static final Path UPLOAD_ROOT =
            Paths.get(System.getProperty("user.dir"), "uploads").toAbsolutePath();

    /** 允许的图片类型 */
    private static final Set<String> ALLOWED_TYPES = Set.of(
            "image/jpeg", "image/png", "image/gif", "image/webp", "image/bmp");

    private static final long MAX_SIZE = 10 * 1024 * 1024; // 10MB

    /**
     * 上传图片（支持多文件）
     * POST /upload
     * 返回: { success: true, data: ["/uploads/20250101/abc123.jpg", ...] }
     */
    @PostMapping
    public Result upload(@RequestParam("files") List<MultipartFile> files) {
        if (files == null || files.isEmpty()) {
            return Result.fail("请选择文件");
        }
        if (files.size() > 9) {
            return Result.fail("最多上传 9 张图片");
        }

        List<String> urls = new ArrayList<>();
        String dateDir = LocalDate.now().format(DateTimeFormatter.ofPattern("yyyyMMdd"));
        Path basePath = UPLOAD_ROOT.resolve(dateDir);

        try {
            Files.createDirectories(basePath);
        } catch (IOException e) {
            log.error("创建上传目录失败: {}", basePath, e);
            return Result.fail("上传失败，请重试");
        }

        for (MultipartFile file : files) {
            if (file.isEmpty()) continue;

            // 校验类型
            String contentType = file.getContentType();
            if (contentType == null || !ALLOWED_TYPES.contains(contentType)) {
                return Result.fail("不支持的文件类型: " + contentType);
            }

            // 校验大小
            if (file.getSize() > MAX_SIZE) {
                return Result.fail("文件过大: " + file.getOriginalFilename());
            }

            try {
                String originalName = file.getOriginalFilename();
                String ext = "";
                if (originalName != null && originalName.contains(".")) {
                    ext = originalName.substring(originalName.lastIndexOf("."));
                }
                String filename = UUID.randomUUID().toString() + ext;
                Path targetPath = basePath.resolve(filename);
                file.transferTo(targetPath.toFile());

                String url = "/uploads/" + dateDir + "/" + filename;
                urls.add(url);
                log.info("上传成功: {} -> {}", originalName, url);
            } catch (IOException e) {
                log.error("文件保存失败: {}", file.getOriginalFilename(), e);
                return Result.fail("上传失败: " + file.getOriginalFilename());
            }
        }

        return Result.ok(urls);
    }
}
