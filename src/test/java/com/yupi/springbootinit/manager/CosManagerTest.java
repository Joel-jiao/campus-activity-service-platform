package com.yupi.springbootinit.manager;

import com.qcloud.cos.COSClient;
import com.qcloud.cos.model.PutObjectRequest;
import com.qcloud.cos.model.PutObjectResult;
import com.yupi.springbootinit.config.CosClientConfig;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.io.File;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Cos 操作单元测试（ENG-01）
 * <p>
 * 纯 Mockito 单元测试：mock COSClient/CosClientConfig，验证 putObject 的 bucket/key/File 透传与返回值；
 * 不加载 Spring 容器、不访问网络、不依赖真实 COS 凭据。
 *
 * @author <a href="https://github.com/liyupi">程序员鱼皮</a>
 * 来源：<a href="https://yupi.icu">编程导航知识星球</a>
 */
@ExtendWith(MockitoExtension.class)
class CosManagerTest {

    @Mock
    private COSClient cosClient;

    @Mock
    private CosClientConfig cosClientConfig;

    @InjectMocks
    private CosManager cosManager;

    @Test
    void putObjectByPath() {
        when(cosClientConfig.getBucket()).thenReturn("def-bucket");
        PutObjectResult expected = new PutObjectResult();
        when(cosClient.putObject(any(PutObjectRequest.class))).thenReturn(expected);

        PutObjectResult actual = cosManager.putObject("def/k.txt", "def/def-sample.txt");

        Assertions.assertSame(expected, actual);
        ArgumentCaptor<PutObjectRequest> captor = ArgumentCaptor.forClass(PutObjectRequest.class);
        verify(cosClient).putObject(captor.capture());
        PutObjectRequest request = captor.getValue();
        Assertions.assertEquals("def-bucket", request.getBucketName());
        Assertions.assertEquals("def/k.txt", request.getKey());
        Assertions.assertEquals("def-sample.txt", request.getFile().getName());
    }

    @Test
    void putObjectByFile() {
        when(cosClientConfig.getBucket()).thenReturn("def-bucket");
        PutObjectResult expected = new PutObjectResult();
        when(cosClient.putObject(any(PutObjectRequest.class))).thenReturn(expected);
        File file = new File("def/def-sample.png");

        PutObjectResult actual = cosManager.putObject("def/k2.png", file);

        Assertions.assertSame(expected, actual);
        ArgumentCaptor<PutObjectRequest> captor = ArgumentCaptor.forClass(PutObjectRequest.class);
        verify(cosClient).putObject(captor.capture());
        PutObjectRequest request = captor.getValue();
        Assertions.assertEquals("def-bucket", request.getBucketName());
        Assertions.assertEquals("def/k2.png", request.getKey());
        Assertions.assertSame(file, request.getFile());
    }
}
