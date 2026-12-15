package com.cu.identityhub.host.file.internal.storage;

import software.amazon.awssdk.core.ResponseInputStream;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.DeleteObjectRequest;
import software.amazon.awssdk.services.s3.model.GetObjectRequest;
import software.amazon.awssdk.services.s3.model.GetObjectResponse;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * s3 后端：S3 兼容对象存储适配（MinIO/OSS/AWS 同一套代码），桶须预置为私有。
 *
 * <p>SDK 异常可能在消息中带桶名与对象键，因此一律包装为不含细节的 IOException，
 * 细节由服务层只记录异常类型，杜绝存储键进入日志。</p>
 *
 * @author kewen
 * @since 2026-12-15
 */
public class S3BlobStorage implements BlobStorage {

    /** S3 客户端。 */
    private final S3Client client;

    /** 目标桶名。 */
    private final String bucket;

    /**
     * 构造 s3 适配器。
     *
     * @param client S3 客户端
     * @param bucket 目标桶名
     */
    public S3BlobStorage(S3Client client, String bucket) {
        this.client = client;
        this.bucket = bucket;
    }

    /** 以已知长度从本地临时文件上传对象。 */
    @Override
    public void put(long fileId, String storageKey, Path contentFile, String contentType) throws IOException {
        try {
            client.putObject(
                    PutObjectRequest.builder()
                            .bucket(bucket)
                            .key(storageKey)
                            .contentLength(Files.size(contentFile))
                            .contentType(contentType)
                            .build(),
                    RequestBody.fromFile(contentFile));
        } catch (RuntimeException e) {
            // 不保留 SDK 异常为 cause：其消息可能带桶名与对象键（存储键），包装须无细节。
            throw new IOException("s3 put failed");
        }
    }

    /** 打开对象读流，流由调用方关闭（SDK 响应流关闭即释放连接）。 */
    @Override
    public InputStream open(long fileId, String storageKey) throws IOException {
        try {
            ResponseInputStream<GetObjectResponse> response = client.getObject(
                    GetObjectRequest.builder().bucket(bucket).key(storageKey).build());
            return response;
        } catch (RuntimeException e) {
            throw new IOException("s3 get failed");
        }
    }

    /** 删除对象；对象不存在时 S3 本身即幂等成功，直接放行。 */
    @Override
    public void delete(long fileId, String storageKey) throws IOException {
        try {
            client.deleteObject(DeleteObjectRequest.builder()
                    .bucket(bucket)
                    .key(storageKey)
                    .build());
        } catch (RuntimeException e) {
            throw new IOException("s3 delete failed");
        }
    }
}
