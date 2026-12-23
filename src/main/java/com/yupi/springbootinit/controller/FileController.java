package com.yupi.springbootinit.controller;

import cn.hutool.core.io.FileUtil;
import com.yupi.springbootinit.common.BaseResponse;
import com.yupi.springbootinit.common.ErrorCode;
import com.yupi.springbootinit.common.ResultUtils;
import com.yupi.springbootinit.exception.BusinessException;
import com.yupi.springbootinit.manager.CosManager;
import com.yupi.springbootinit.model.dto.file.UploadFileRequest;
import com.yupi.springbootinit.model.entity.User;
import com.yupi.springbootinit.model.enums.FileUploadBizEnum;
import com.yupi.springbootinit.service.UserService;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.RandomStringUtils;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import javax.annotation.Resource;
import javax.servlet.http.HttpServletRequest;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/**
 * 文件接口
 *
 * @author <a href="https://github.com/liyupi">程序员鱼皮</a>
 * 来源：<a href="https://yupi.icu">编程导航知识星球</a>
 */
@RestController
@RequestMapping("/file")
@Slf4j
public class FileController {

    /**
     * 头像大小上限 1MB
     */
    static final long MAX_AVATAR_BYTES = 1024 * 1024L;

    /**
     * 活动封面 / 评价图片大小上限 5MB
     */
    static final long MAX_MEDIA_BYTES = 5 * 1024 * 1024L;

    /**
     * 允许上传的图片后缀（统一小写比较；不允许 svg，避免脚本内容托管风险）
     */
    static final List<String> ALLOWED_IMAGE_SUFFIXES = Arrays.asList("jpeg", "jpg", "png", "webp");

    /**
     * 文件头读取长度（WebP 魔数跨前 12 字节）
     */
    static final int HEADER_LENGTH = 12;

    /**
     * JPEG 魔数（前 3 字节：FF D8 FF）
     */
    private static final byte[] JPEG_MAGIC = {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF};

    /**
     * PNG 魔数（8 字节：89 50 4E 47 0D 0A 1A 0A）
     */
    private static final byte[] PNG_MAGIC = {(byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A};

    @Resource
    private UserService userService;

    @Resource
    private CosManager cosManager;

    /**
     * COS 访问域名（F6 D-5：env CASP_COS_HOST 覆盖，dev 默认 https://yupi.icu）
     */
    @Value("${casp.cos.host:https://yupi.icu}")
    private String cosHost;

    /**
     * 文件上传
     *
     * @param multipartFile
     * @param uploadFileRequest
     * @param request
     * @return
     */
    @PostMapping("/upload")
    public BaseResponse<String> uploadFile(@RequestPart("file") MultipartFile multipartFile,
            UploadFileRequest uploadFileRequest, HttpServletRequest request) {
        String biz = uploadFileRequest.getBiz();
        FileUploadBizEnum fileUploadBizEnum = FileUploadBizEnum.getEnumByValue(biz);
        if (fileUploadBizEnum == null) {
            throw new BusinessException(ErrorCode.PARAMS_ERROR);
        }
        validFile(multipartFile, fileUploadBizEnum);
        User loginUser = userService.getLoginUser(request);
        // 文件目录：根据业务、用户来划分；文件名仅用随机串 + 归一后缀，不保留原文件名（防路径穿越/非法字符）
        String uuid = RandomStringUtils.randomAlphanumeric(8);
        String filename = uuid + "." + resolveSuffix(multipartFile.getOriginalFilename());
        String filepath = String.format("/%s/%s/%s", fileUploadBizEnum.getValue(), loginUser.getId(), filename);
        File file = null;
        try {
            // 上传文件（临时文件使用固定安全前缀，避免原文件名/路径参与临时文件创建）
            file = File.createTempFile("casp-upload-", ".tmp");
            multipartFile.transferTo(file);
            cosManager.putObject(filepath, file);
            // 返回可访问地址（F6 D-5：域名可配置）
            return ResultUtils.success(cosHost + filepath);
        } catch (Exception e) {
            log.error("file upload error, filepath = " + filepath, e);
            throw new BusinessException(ErrorCode.SYSTEM_ERROR, "上传失败");
        } finally {
            if (file != null) {
                // 删除临时文件
                boolean delete = file.delete();
                if (!delete) {
                    log.error("file delete error, filepath = {}", filepath);
                }
            }
        }
    }

    /**
     * 校验文件：非空、按业务类型限制大小、后缀白名单（小写比较）、文件头魔数
     * <p>P0 D-1：user_avatar ≤1MB；activity_cover / activity_feedback ≤5MB；均仅允许 jpeg/jpg/png/webp。
     * SEC-07：后缀白名单后再校验文件头魔数（JPEG/PNG/WebP），拒绝伪造扩展名的非图片内容。
     * 包级可见以便单元测试直接断言。
     *
     * @param multipartFile     上传文件
     * @param fileUploadBizEnum 业务类型
     */
    void validFile(MultipartFile multipartFile, FileUploadBizEnum fileUploadBizEnum) {
        if (multipartFile == null || multipartFile.isEmpty()) {
            throw new BusinessException(ErrorCode.PARAMS_ERROR, "文件不能为空");
        }
        long maxBytes = FileUploadBizEnum.USER_AVATAR.equals(fileUploadBizEnum) ? MAX_AVATAR_BYTES : MAX_MEDIA_BYTES;
        if (multipartFile.getSize() > maxBytes) {
            throw new BusinessException(ErrorCode.PARAMS_ERROR,
                    "文件大小不能超过 " + (maxBytes / (1024 * 1024L)) + "M");
        }
        String suffix = resolveSuffix(multipartFile.getOriginalFilename());
        if (!ALLOWED_IMAGE_SUFFIXES.contains(suffix)) {
            throw new BusinessException(ErrorCode.PARAMS_ERROR, "文件类型错误");
        }
        // SEC-07：校验真实文件头，防止伪造后缀上传任意内容
        byte[] header = new byte[HEADER_LENGTH];
        int headerLength = readHeader(multipartFile, header);
        if (!matchesImageMagic(suffix, header, headerLength)) {
            throw new BusinessException(ErrorCode.PARAMS_ERROR, "文件内容与后缀不匹配");
        }
    }

    /**
     * 读取文件头（最多 HEADER_LENGTH 字节），不整文件缓冲
     *
     * @param multipartFile 上传文件
     * @param header        复用的头部缓冲区
     * @return 实际读取字节数
     */
    static int readHeader(MultipartFile multipartFile, byte[] header) {
        int total = 0;
        try (InputStream inputStream = multipartFile.getInputStream()) {
            while (total < header.length) {
                int read = inputStream.read(header, total, header.length - total);
                if (read < 0) {
                    break;
                }
                total += read;
            }
        } catch (IOException e) {
            throw new BusinessException(ErrorCode.PARAMS_ERROR, "文件读取失败");
        }
        return total;
    }

    /**
     * 按后缀校验文件头魔数（SEC-07）
     * <p>jpg/jpeg → FF D8 FF；png → 89 50 4E 47 0D 0A 1A 0A；webp → 0–3 为 RIFF 且 8–11 为 WEBP。
     *
     * @param suffix 小写后缀
     * @param header 文件头字节
     * @param length 实际读取字节数
     * @return 是否与后缀匹配
     */
    static boolean matchesImageMagic(String suffix, byte[] header, int length) {
        if (suffix == null || suffix.isEmpty() || header == null || length <= 0) {
            return false;
        }
        if ("jpg".equals(suffix) || "jpeg".equals(suffix)) {
            return length >= JPEG_MAGIC.length && prefixMatches(header, JPEG_MAGIC, JPEG_MAGIC.length);
        }
        if ("png".equals(suffix)) {
            return length >= PNG_MAGIC.length && prefixMatches(header, PNG_MAGIC, PNG_MAGIC.length);
        }
        if ("webp".equals(suffix)) {
            return length >= HEADER_LENGTH
                    && header[0] == 'R' && header[1] == 'I' && header[2] == 'F' && header[3] == 'F'
                    && header[8] == 'W' && header[9] == 'E' && header[10] == 'B' && header[11] == 'P';
        }
        return false;
    }

    /**
     * 判断文件头是否以指定魔数开头
     *
     * @param data   文件头
     * @param magic  魔数
     * @param length 魔数长度
     * @return 是否匹配
     */
    private static boolean prefixMatches(byte[] data, byte[] magic, int length) {
        for (int i = 0; i < length; i++) {
            if (data[i] != magic[i]) {
                return false;
            }
        }
        return true;
    }

    /**
     * 取原文件名后缀并归一为小写；空文件名/无后缀返回空串
     *
     * @param originalFilename 原始文件名
     * @return 小写后缀（不含点）
     */
    static String resolveSuffix(String originalFilename) {
        String suffix = FileUtil.getSuffix(originalFilename);
        return suffix == null ? "" : suffix.toLowerCase(Locale.ROOT);
    }
}
