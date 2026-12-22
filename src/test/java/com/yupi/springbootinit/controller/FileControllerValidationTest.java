package com.yupi.springbootinit.controller;

import com.yupi.springbootinit.exception.BusinessException;
import com.yupi.springbootinit.model.enums.FileUploadBizEnum;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;

/**
 * 文件上传校验单元测试（P0 D-1）
 * <p>纯单元测试，不启动 Spring 上下文：覆盖三类 biz 的大小上限、后缀白名单（小写比较、去 svg）、空文件与后缀归一。
 *
 * @author campus-activity
 */
public class FileControllerValidationTest {

    private final FileController controller = new FileController();

    private static MockMultipartFile mockFile(String originalFilename, int size) {
        return new MockMultipartFile("file", originalFilename, "application/octet-stream", new byte[size]);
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
    void resolveSuffix_lowercasesAndHandlesBlank() {
        Assertions.assertEquals("jpg", FileController.resolveSuffix("A.JPG"));
        Assertions.assertEquals("", FileController.resolveSuffix("noext"));
        Assertions.assertEquals("", FileController.resolveSuffix(null));
    }
}
