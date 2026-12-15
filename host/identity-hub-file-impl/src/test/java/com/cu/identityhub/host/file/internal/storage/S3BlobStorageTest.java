package com.cu.identityhub.host.file.internal.storage;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import software.amazon.awssdk.core.ResponseInputStream;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.DeleteObjectRequest;
import software.amazon.awssdk.services.s3.model.GetObjectRequest;
import software.amazon.awssdk.services.s3.model.GetObjectResponse;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;
import software.amazon.awssdk.services.s3.model.S3Exception;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * s3 适配器冒烟测试（无 Docker 环境兜底）：验证请求组装与异常包装不泄露存储键。
 *
 * @author kewen
 * @since 2026-12-15
 */
class S3BlobStorageTest {

    @TempDir
    Path tempDir;

    @Test
    void putGetDeleteDelegatesToS3Client() throws Exception {
        S3Client client = mock(S3Client.class);
        @SuppressWarnings("unchecked")
        ResponseInputStream<GetObjectResponse> response = mock(ResponseInputStream.class);
        when(response.read()).thenReturn(-1);
        when(client.getObject(any(GetObjectRequest.class))).thenReturn(response);

        S3BlobStorage storage = new S3BlobStorage(client, "bucket-x");
        Path contentFile = tempDir.resolve("content.bin");
        Files.write(contentFile, new byte[]{1, 2, 3});

        storage.put(11L, "files/2026/01/01/11", contentFile, "image/png");
        try (var in = storage.open(11L, "files/2026/01/01/11")) {
            assertThat(in).isSameAs(response);
        }
        storage.delete(11L, "files/2026/01/01/11");

        verify(client).putObject(any(PutObjectRequest.class), any(software.amazon.awssdk.core.sync.RequestBody.class));
        verify(client).getObject(any(GetObjectRequest.class));
        verify(client).deleteObject(any(DeleteObjectRequest.class));
    }

    @Test
    void sdkFailureIsWrappedWithoutStorageKey() throws Exception {
        S3Client client = mock(S3Client.class);
        when(client.putObject(any(PutObjectRequest.class), any(software.amazon.awssdk.core.sync.RequestBody.class)))
                .thenThrow(S3Exception.builder().message("boom with key files/secret").build());
        S3BlobStorage storage = new S3BlobStorage(client, "bucket-x");
        Path contentFile = tempDir.resolve("content.bin");
        Files.write(contentFile, new byte[]{1});

        assertThatThrownBy(() -> storage.put(11L, "files/secret-key-1", contentFile, "image/png"))
                .isInstanceOf(IOException.class)
                .hasMessage("s3 put failed")
                .hasMessageNotContaining("files/secret");
    }

    @Test
    void openReturnsStreamContent() throws Exception {
        // 用真实 ResponseInputStream 包裹字节流，验证透传读取。
        var abortable = software.amazon.awssdk.http.AbortableInputStream.create(
                new ByteArrayInputStream("hello".getBytes(java.nio.charset.StandardCharsets.UTF_8)));
        ResponseInputStream<GetObjectResponse> response =
                new ResponseInputStream<>(GetObjectResponse.builder().build(), abortable);
        S3Client client = mock(S3Client.class);
        when(client.getObject(any(GetObjectRequest.class))).thenReturn(response);
        S3BlobStorage storage = new S3BlobStorage(client, "bucket-x");

        try (var in = storage.open(1L, "k")) {
            assertThat(new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8)).isEqualTo("hello");
        }
    }
}
