package com.yupi.springbootinit.controller;

import com.yupi.springbootinit.exception.BusinessException;
import com.yupi.springbootinit.model.enums.FileUploadBizEnum;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;

import java.nio.charset.StandardCharsets;

/**
 * 文件上传校验单元测试（P0 D-1 + SEC-07 魔数）
 * <p>纯单元测试，不启动 Spring 上下文：覆盖三类 biz 的大小上限、后缀白名单（小写比较、去 svg）、空文件、
 * 后缀归一以及 JPEG/PNG/WebP 文件头魔数与后缀一致性。
 *
 * @author campus-activity
 */
public class FileControllerValidationTest {

    private final FileController controller = new FileController();

    private static MockMultipartFile mockFile(String originalFilename, int size) {
        byte[] bytes = new byte[size];
        byte[] magic = magicFor(FileController.resolveSuffix(originalFilename));
        if (magic != null) {
            System.arraycopy(magic, 0, bytes, 0, Math.min(magic.length, size));
        }
        return new MockMultipartFile("file", originalFilename, "application/octet-stream", bytes);
    }

    private static byte[] magicFor(String suffix) {
        if ("jpg".equals(suffix) || "jpeg".equals(suffix)) {
            return new byte[]{(byte) 0xFF, (byte) 0xD8, (byte) 0xFF};
        }
        if ("png".equals(suffix)) {
            return new byte[]{(byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A};
        }
        if ("webp".equals(suffix)) {
            return new byte[]{'R', 'I', 'F', 'F', 0, 0, 0, 0, 'W', 'E', 'B', 'P'};
        }
        return null;
    }

    @Test
    void avatar_acceptsJpegWithin1MB() {
        Assertions.assertDoesNotThrow(() ->
                controller.validFile(mockFile("avatar.jpg", 1024 * 1024), FileUploadBizEnum.USER_AVATAR));
    }

    @Test
    void avatar_acceptsUppercaseSuffix() {
        Assertions.assertDoesNotThrow(() ->
                controller.validFile(mockFile("avatar.JPG", 1024), FileUploadBizEnum.USER_AVATAR));
    }

    @Test
    void avatar_rejectsOver1MB() {
        BusinessException ex = Assertions.assertThrows(BusinessException.class, () ->
                controller.validFile(mockFile("avatar.jpg", 1024 * 1024 + 1), FileUploadBizEnum.USER_AVATAR));
        Assertions.assertEquals(40000, ex.getCode());
        Assertions.assertEquals("文件大小不能超过 1M", ex.getMessage());
    }

    @Test
    void avatar_rejectsSvgSuffix() {
        BusinessException ex = Assertions.assertThrows(BusinessException.class, () ->
                controller.validFile(mockFile("avatar.svg", 1024), FileUploadBizEnum.USER_AVATAR));
        Assertions.assertEquals(40000, ex.getCode());
        Assertions.assertEquals("文件类型错误", ex.getMessage());
    }

    @Test
    void rejectsEmptyFile() {
        BusinessException ex = Assertions.assertThrows(BusinessException.class, () ->
                controller.validFile(mockFile("avatar.png", 0), FileUploadBizEnum.USER_AVATAR));
        Assertions.assertEquals(40000, ex.getCode());
        Assertions.assertEquals("文件不能为空", ex.getMessage());
    }

    @Test
    void cover_accepts5MB() {
        Assertions.assertDoesNotThrow(() ->
                controller.validFile(mockFile("cover.png", 5 * 1024 * 1024), FileUploadBizEnum.ACTIVITY_COVER));
    }

    @Test
    void cover_rejectsOver5MB() {
        BusinessException ex = Assertions.assertThrows(BusinessException.class, () ->
                controller.validFile(mockFile("cover.png", 5 * 1024 * 1024 + 1), FileUploadBizEnum.ACTIVITY_COVER));
        Assertions.assertEquals(40000, ex.getCode());
        Assertions.assertEquals("文件大小不能超过 5M", ex.getMessage());
    }

    @Test
    void cover_rejectsUnsupportedSuffix() {
        BusinessException ex = Assertions.assertThrows(BusinessException.class, () ->
                controller.validFile(mockFile("cover.gif", 1024), FileUploadBizEnum.ACTIVITY_COVER));
        Assertions.assertEquals(40000, ex.getCode());
        Assertions.assertEquals("文件类型错误", ex.getMessage());
    }

    @Test
    void feedback_acceptsWebp() {
        Assertions.assertDoesNotThrow(() ->
                controller.validFile(mockFile("photo.webp", 1024), FileUploadBizEnum.ACTIVITY_FEEDBACK));
    }

    @Test
    void feedback_rejectsOver5MB() {
        BusinessException ex = Assertions.assertThrows(BusinessException.class, () ->
                controller.validFile(mockFile("photo.jpg", 5 * 1024 * 1024 + 1), FileUploadBizEnum.ACTIVITY_FEEDBACK));
        Assertions.assertEquals(40000, ex.getCode());
    }

    @Test
    void magic_acceptsJpegAndJpgAlias() {
        Assertions.assertDoesNotThrow(() ->
                controller.validFile(mockFile("a.jpg", 1024), FileUploadBizEnum.USER_AVATAR));
        Assertions.assertDoesNotThrow(() ->
                controller.validFile(mockFile("a.JPEG", 1024), FileUploadBizEnum.USER_AVATAR));
    }

    @Test
    void magic_acceptsPng() {
        Assertions.assertDoesNotThrow(() ->
                controller.validFile(mockFile("a.png", 1024), FileUploadBizEnum.ACTIVITY_COVER));
    }

    @Test
    void magic_acceptsWebp() {
        Assertions.assertDoesNotThrow(() ->
                controller.validFile(mockFile("a.webp", 1024), FileUploadBizEnum.ACTIVITY_FEEDBACK));
    }

    @Test
    void magic_rejectsPngHeaderWithJpgSuffix() {
        byte[] bytes = new byte[1024];
        byte[] pngMagic = magicFor("png");
        System.arraycopy(pngMagic, 0, bytes, 0, pngMagic.length);
        MockMultipartFile file = new MockMultipartFile("file", "fake.jpg", "image/jpeg", bytes);
        BusinessException ex = Assertions.assertThrows(BusinessException.class, () ->
                controller.validFile(file, FileUploadBizEnum.USER_AVATAR));
        Assertions.assertEquals(40000, ex.getCode());
        Assertions.assertEquals("文件内容与后缀不匹配", ex.getMessage());
    }

    @Test
    void magic_rejectsTextSpoofedAsJpg() {
        MockMultipartFile file = new MockMultipartFile("file", "fake.jpg", "image/jpeg",
                "not an image".getBytes(StandardCharsets.UTF_8));
        BusinessException ex = Assertions.assertThrows(BusinessException.class, () ->
                controller.validFile(file, FileUploadBizEnum.ACTIVITY_COVER));
        Assertions.assertEquals(40000, ex.getCode());
        Assertions.assertEquals("文件内容与后缀不匹配", ex.getMessage());
    }

    @Test
    void magic_rejectsTruncatedWebp() {
        MockMultipartFile shortWebp = new MockMultipartFile("file", "fake.webp", "image/webp",
                new byte[]{'R', 'I', 'F', 'F'});
        BusinessException shortEx = Assertions.assertThrows(BusinessException.class, () ->
                controller.validFile(shortWebp, FileUploadBizEnum.ACTIVITY_FEEDBACK));
        Assertions.assertEquals(40000, shortEx.getCode());
        Assertions.assertEquals("文件内容与后缀不匹配", shortEx.getMessage());

        MockMultipartFile wrongContainer = new MockMultipartFile("file", "fake.webp", "image/webp",
                new byte[]{'R', 'I', 'F', 'F', 0, 0, 0, 0, 'A', 'V', 'I', 'F'});
        BusinessException wrongEx = Assertions.assertThrows(BusinessException.class, () ->
                controller.validFile(wrongContainer, FileUploadBizEnum.ACTIVITY_FEEDBACK));
        Assertions.assertEquals(40000, wrongEx.getCode());
        Assertions.assertEquals("文件内容与后缀不匹配", wrongEx.getMessage());
    }

    @Test
    void resolveSuffix_lowercasesAndHandlesBlank() {
        Assertions.assertEquals("jpg", FileController.resolveSuffix("A.JPG"));
        Assertions.assertEquals("", FileController.resolveSuffix("noext"));
        Assertions.assertEquals("", FileController.resolveSuffix(null));
    }
}
