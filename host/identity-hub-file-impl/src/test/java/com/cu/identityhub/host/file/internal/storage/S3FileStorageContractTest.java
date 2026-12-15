package com.cu.identityhub.host.file.internal.storage;

import com.cu.identityhub.core.id.SnowflakeIdGenerator;
import com.cu.identityhub.host.file.FileStorageService;
import com.cu.identityhub.host.file.internal.DefaultFileStorageService;
import com.cu.identityhub.host.file.internal.config.FileProperties;
import com.cu.identityhub.host.file.internal.config.FileStorageProvider;
import org.junit.jupiter.api.BeforeAll;
import org.testcontainers.containers.MinIOContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.S3Configuration;
import software.amazon.awssdk.services.s3.model.CreateBucketRequest;
import software.amazon.awssdk.services.s3.model.DeleteObjectRequest;
import software.amazon.awssdk.services.s3.model.ListObjectsV2Request;

import java.net.URI;
import java.nio.file.Path;

/**
 * s3 后端契约：连接真实 S3 兼容服务（MinIO 容器）运行共享契约；无 Docker 时明确跳过，不冒充通过。
 *
 * @author kewen
 * @since 2026-12-15
 */
@Testcontainers(disabledWithoutDocker = true)
class S3FileStorageContractTest extends FileStorageContractTest {

    /** 桶名（契约测试专用）。 */
    private static final String BUCKET = "file-contract-test";

    /** MinIO 容器。 */
    @Container
    static final MinIOContainer MINIO = new MinIOContainer("minio/minio:latest")
            .withUserName("minioadmin")
            .withPassword("minioadmin");

    /** 内存仓储（s3 后端下元数据可为内存实现，后端本身是真实对象存储）。 */
    private static final InMemoryFileRepository REPOSITORY = new InMemoryFileRepository();

    /** 直连容器的 S3 客户端，仅用于建桶与清桶。 */
    private static S3Client client;

    /** 被测服务。 */
    private static FileStorageService service;

    @BeforeAll
    static void setUp() {
        FileProperties properties = new FileProperties();
        properties.setProvider(FileStorageProvider.S3);
        properties.getS3().setEndpoint(MINIO.getS3URL());
        properties.getS3().setRegion("us-east-1");
        properties.getS3().setBucket(BUCKET);
        properties.getS3().setAccessKey(MINIO.getUserName());
        properties.getS3().setSecretKey(MINIO.getPassword());
        properties.getS3().setPathStyleAccess(true);

        client = S3Client.builder()
                .endpointOverride(URI.create(MINIO.getS3URL()))
                .region(Region.US_EAST_1)
                .credentialsProvider(StaticCredentialsProvider.create(
                        AwsBasicCredentials.create(MINIO.getUserName(), MINIO.getPassword())))
                .serviceConfiguration(S3Configuration.builder().pathStyleAccessEnabled(true).build())
                .build();
        client.createBucket(CreateBucketRequest.builder().bucket(BUCKET).build());

        SnowflakeIdGenerator idGenerator = new SnowflakeIdGenerator(5, 5);
        FileBlobStorageRegistry registry = new FileBlobStorageRegistry(
                properties,
                new DatabaseBlobStorage(REPOSITORY, idGenerator, properties),
                new LocalBlobStorage(Path.of("target", "unused-local-files")));
        service = new DefaultFileStorageService(
                REPOSITORY, new FilePolicyResolver(properties), registry, idGenerator);
    }

    @Override
    protected FileStorageService service() {
        return service;
    }

    /** 清空元数据内存与桶内对象，保持用例隔离。 */
    @Override
    protected void resetStorage() {
        REPOSITORY.reset();
        client.listObjectsV2(ListObjectsV2Request.builder().bucket(BUCKET).build())
                .contents()
                .forEach(object -> client.deleteObject(DeleteObjectRequest.builder()
                        .bucket(BUCKET)
                        .key(object.key())
                        .build()));
    }
}
