package com.cu.identityhub.host.file.internal;

import com.cu.identityhub.core.exception.BusinessException;
import com.cu.identityhub.core.exception.ErrorCategory;
import com.cu.identityhub.core.id.SnowflakeIdGenerator;
import com.cu.identityhub.host.file.FileErrors;
import com.cu.identityhub.host.file.FileStorageService;
import com.cu.identityhub.host.file.StoreFileCommand;
import com.cu.identityhub.host.file.FileStreamConsumer;
import com.cu.identityhub.host.file.StoredFileView;
import com.cu.identityhub.host.file.internal.config.FileStorageProvider;
import com.cu.identityhub.host.file.internal.repository.FileMetadata;
import com.cu.identityhub.host.file.internal.repository.FileRepository;
import com.cu.identityhub.host.file.internal.storage.BlobStorage;
import com.cu.identityhub.host.file.internal.storage.ContentTypeSniffer;
import com.cu.identityhub.host.file.internal.storage.FileBlobStorageRegistry;
import com.cu.identityhub.host.file.internal.storage.FilePolicy;
import com.cu.identityhub.host.file.internal.storage.FilePolicyResolver;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.HexFormat;
import java.util.Optional;

/**
 * 文件存储服务实现：写入管线（落盘计数、摘要、嗅探、策略裁决）与按行分发的读删。
 *
 * <p>安全纪律：日志与异常永远只带文件 ID 与失败类型，绝不记录存储键、存储路径、
 * 对象存储凭据或文件内容；文件 ID 在日志中出现是可接受的排障信息。</p>
 *
 * @author kewen
 * @since 2026-12-15
 */
public class DefaultFileStorageService implements FileStorageService {

    /** 服务日志。 */
    private static final Logger log = LoggerFactory.getLogger(DefaultFileStorageService.class);

    /** 嗅探前缀留存字节数。 */
    private static final int SNIFF_PREFIX_BYTES = 16;

    /** 流拷贝缓冲区字节数。 */
    private static final int COPY_BUFFER_BYTES = 8192;

    /** 元数据仓储。 */
    private final FileRepository repository;

    /** 策略解析器。 */
    private final FilePolicyResolver policyResolver;

    /** 存储适配器注册表。 */
    private final FileBlobStorageRegistry registry;

    /** 雪花 ID 生成器。 */
    private final SnowflakeIdGenerator idGenerator;

    /**
     * 构造文件存储服务。
     *
     * @param repository     元数据仓储
     * @param policyResolver 策略解析器
     * @param registry       存储适配器注册表
     * @param idGenerator    雪花 ID 生成器
     */
    public DefaultFileStorageService(FileRepository repository,
                                     FilePolicyResolver policyResolver,
                                     FileBlobStorageRegistry registry,
                                     SnowflakeIdGenerator idGenerator) {
        this.repository = repository;
        this.policyResolver = policyResolver;
        this.registry = registry;
        this.idGenerator = idGenerator;
    }

    /**
     * 写入管线顺序固定：策略 → 落盘计数与摘要 → 嗅探裁决 → 写后端 → 登记元数据。
     * 先落内容后插行，保证失败时不产生悬空元数据；插行失败则尽力回收刚写入的内容。
     */
    @Override
    public StoredFileView store(StoreFileCommand command) {
        // 空命令按业务类型未配置拒绝（VALIDATION），禁止在解引用时逸出裸 NPE 变 500。
        if (command == null || command.bizType() == null) {
            throw new BusinessException(FileErrors.BIZ_TYPE_NOT_CONFIGURED, ErrorCategory.VALIDATION,
                    "bizType: REQUIRED");
        }
        FilePolicy policy = policyResolver.resolve(command.bizType())
                .orElseThrow(() -> new BusinessException(
                        FileErrors.BIZ_TYPE_NOT_CONFIGURED, ErrorCategory.VALIDATION,
                        "bizType: NOT_CONFIGURED"));
        FileStorageProvider active = registry.activeProvider();
        if (active == null) {
            throw new BusinessException(FileErrors.STORAGE_NOT_CONFIGURED, ErrorCategory.UNAVAILABLE,
                    "storage provider not configured");
        }
        // database 后端的硬上限同样在落盘计数阶段生效，超过即中止，不必等写库时才失败。
        long effectiveLimit = active == FileStorageProvider.DATABASE
                ? Math.min(policy.maxSizeBytes(), registry.databaseMaxSizeBytes())
                : policy.maxSizeBytes();

        Path tempFile = null;
        try {
            tempFile = Files.createTempFile("file-upload-", ".tmp");
            SpooledContent spooled = spoolToTempFile(command.content(), tempFile, effectiveLimit);
            String contentType = ContentTypeSniffer.sniff(spooled.prefix(), spooled.prefixLength());
            if (contentType == null || !policy.allowedContentTypes().contains(contentType)) {
                throw new BusinessException(FileErrors.CONTENT_TYPE_NOT_ALLOWED, ErrorCategory.VALIDATION,
                        "contentType: NOT_ALLOWED");
            }

            long fileId = idGenerator.nextId();
            String storageKey = storageKey(fileId);
            BlobStorage storage;
            try {
                // 适配器查找一并纳入本 try：未配置适配器时统一译为存储失败，避免裸异常逸出。
                storage = registry.adapterFor(active);
                storage.put(fileId, storageKey, tempFile, contentType);
            } catch (IOException | RuntimeException e) {
                log.warn("file content put failed fileId={} errorType={}", fileId, e.getClass().getSimpleName());
                throw new BusinessException(FileErrors.STORAGE_FAILURE, ErrorCategory.UNAVAILABLE,
                        "storage put failed");
            }

            long now = Instant.now().toEpochMilli();
            FileMetadata metadata = new FileMetadata(
                    fileId,
                    storageKey,
                    active.getConfigValue(),
                    sanitizeOriginalName(command.originalName()),
                    contentType,
                    spooled.sizeBytes(),
                    spooled.sha256Hex(),
                    command.bizType(),
                    command.uploadedBy(),
                    FileMetadata.STATUS_READY,
                    now,
                    now);
            try {
                repository.insertMetadata(metadata);
            } catch (RuntimeException e) {
                // 内容已落、登记失败：尽力回收物理内容，避免留下无主对象；回收失败只告警（孤儿不可达，留清扫）。
                try {
                    storage.delete(fileId, storageKey);
                } catch (Exception cleanupFailure) {
                    log.warn("file content cleanup after metadata failure failed fileId={} errorType={}",
                            fileId, cleanupFailure.getClass().getSimpleName());
                }
                log.warn("file metadata insert failed fileId={} errorType={}", fileId, e.getClass().getSimpleName());
                throw new BusinessException(FileErrors.STORAGE_FAILURE, ErrorCategory.UNAVAILABLE,
                        "storage metadata insert failed");
            }
            return toView(metadata);
        } catch (IOException e) {
            log.warn("file spool failed errorType={}", e.getClass().getSimpleName());
            throw new BusinessException(FileErrors.STORAGE_FAILURE, ErrorCategory.UNAVAILABLE,
                    "storage spool failed");
        } finally {
            if (tempFile != null) {
                try {
                    Files.deleteIfExists(tempFile);
                } catch (IOException ignored) {
                    // 临时文件残留由操作系统临时目录回收，不影响业务结果。
                }
            }
        }
    }

    /**
     * 回调式读取：服务打开内容流、回调消费、回调返回后由 try-with-resources 关流，
     * 无论消费者正常返回还是抛错，流都必然关闭；存储打开失败按存储故障报错，
     * 消费者自己的 IOException 原样上抛（那是调用方的写出失败，不是存储故障）。
     */
    @Override
    public void read(long fileId, FileStreamConsumer consumer) throws IOException {
        FileMetadata metadata = requireReady(fileId);
        BlobStorage storage = adapterForRow(metadata, fileId);
        InputStream content;
        try {
            content = storage.open(fileId, metadata.storageKey());
        } catch (IOException | RuntimeException e) {
            log.warn("file content open failed fileId={} errorType={}", fileId, e.getClass().getSimpleName());
            throw new BusinessException(FileErrors.STORAGE_FAILURE, ErrorCategory.UNAVAILABLE,
                    "storage open failed");
        }
        StoredFileView view = toView(metadata);
        try (content) {
            consumer.accept(view, content);
        }
    }

    /** 元数据查询：已删除行与不存在行一致返回空。 */
    @Override
    public Optional<StoredFileView> getMetadata(long fileId) {
        return repository.findById(fileId)
                .filter(metadata -> metadata.status() == FileMetadata.STATUS_READY)
                .map(this::toView);
    }

    /**
     * 删除顺序：先条件失效元数据（并发删除只有一个赢家），再删物理内容，
     * 物理删除失败时保留已删除行待清扫但不向调用方报错——文件对业务已不可见。
     */
    @Override
    public void delete(long fileId) {
        FileMetadata metadata = requireReady(fileId);
        boolean transitioned = repository.markDeleted(fileId, Instant.now().toEpochMilli());
        if (!transitioned) {
            throw notFound();
        }
        try {
            BlobStorage storage = registry.adapterFor(FileStorageProvider.fromConfig(metadata.storageProvider()));
            storage.delete(fileId, metadata.storageKey());
            repository.deleteMetadataRow(fileId);
        } catch (Exception e) {
            log.warn("file physical delete failed fileId={} errorType={}", fileId, e.getClass().getSimpleName());
        }
    }

    /** 取就绪元数据，不存在或已删除统一按不存在报错。 */
    private FileMetadata requireReady(long fileId) {
        return repository.findById(fileId)
                .filter(metadata -> metadata.status() == FileMetadata.STATUS_READY)
                .orElseThrow(this::notFound);
    }

    /** 不存在错误（不区分「从未存在」与「已删除」，避免存在性探测）。 */
    private BusinessException notFound() {
        return new BusinessException(FileErrors.FILE_NOT_FOUND, ErrorCategory.NOT_FOUND, "file: NOT_FOUND");
    }

    /** 按元数据行记录的后端取适配器；后端不可识别按存储失败处理。 */
    private BlobStorage adapterForRow(FileMetadata metadata, long fileId) {
        try {
            return registry.adapterFor(FileStorageProvider.fromConfig(metadata.storageProvider()));
        } catch (RuntimeException e) {
            log.warn("file storage adapter unavailable fileId={} errorType={}",
                    fileId, e.getClass().getSimpleName());
            throw new BusinessException(FileErrors.STORAGE_FAILURE, ErrorCategory.UNAVAILABLE,
                    "storage adapter unavailable");
        }
    }

    /** 服务端存储键：日期分片 + 雪花 ID，纯安全字符，与任何用户信息无关。 */
    private String storageKey(long fileId) {
        String datePath = LocalDate.now(ZoneOffset.UTC).format(DateTimeFormatter.ISO_LOCAL_DATE);
        return "files/" + datePath.replace('-', '/') + "/" + fileId;
    }

    /** 元数据转对外视图（不带存储键）。 */
    private StoredFileView toView(FileMetadata metadata) {
        return new StoredFileView(
                metadata.id(),
                metadata.originalName(),
                metadata.contentType(),
                metadata.sizeBytes(),
                metadata.sha256(),
                metadata.bizType(),
                metadata.uploadedBy(),
                metadata.storageProvider(),
                metadata.createTime());
    }

    /**
     * 把入参流落到临时文件，同时累计字节、计算 sha256 并留存嗅探前缀。
     * 超过上限立即中止：不能等读完才拒绝，恶意大流必须在计数阶段被截断。
     */
    private SpooledContent spoolToTempFile(InputStream content, Path tempFile, long limitBytes) throws IOException {
        if (content == null) {
            throw new BusinessException(FileErrors.CONTENT_TYPE_NOT_ALLOWED, ErrorCategory.VALIDATION,
                    "content: EMPTY");
        }
        MessageDigest digest = newSha256();
        byte[] prefix = new byte[SNIFF_PREFIX_BYTES];
        int prefixLength = 0;
        long total = 0;
        byte[] buffer = new byte[COPY_BUFFER_BYTES];
        try (OutputStream out = Files.newOutputStream(tempFile)) {
            int read;
            while ((read = content.read(buffer)) != -1) {
                total += read;
                if (total > limitBytes) {
                    throw new BusinessException(FileErrors.FILE_TOO_LARGE, ErrorCategory.VALIDATION,
                            "size: TOO_LARGE");
                }
                digest.update(buffer, 0, read);
                if (prefixLength < SNIFF_PREFIX_BYTES) {
                    int copy = Math.min(read, SNIFF_PREFIX_BYTES - prefixLength);
                    System.arraycopy(buffer, 0, prefix, prefixLength, copy);
                    prefixLength += copy;
                }
                out.write(buffer, 0, read);
            }
        }
        return new SpooledContent(total, prefix, prefixLength, HexFormat.of().formatHex(digest.digest()));
    }

    /** 创建 sha256 摘要器（算法恒存在，异常视为环境故障）。 */
    private MessageDigest newSha256() {
        try {
            return MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 not available", e);
        }
    }

    /**
     * 消毒原始文件名：只保留末段文件名，去控制字符与路径分隔符，截断到列宽。
     * 原始名只用于展示与下载命名，任何阶段都不得用作存储路径。
     */
    static String sanitizeOriginalName(String originalName) {
        if (originalName == null || originalName.isBlank()) {
            return "file";
        }
        String name = originalName.replace('\\', '/');
        int slash = name.lastIndexOf('/');
        if (slash >= 0) {
            name = name.substring(slash + 1);
        }
        StringBuilder cleaned = new StringBuilder(name.length());
        for (int i = 0; i < name.length(); i++) {
            char c = name.charAt(i);
            if (!Character.isISOControl(c)) {
                cleaned.append(c);
            }
        }
        String result = cleaned.toString().trim();
        if (result.isBlank() || result.equals(".") || result.equals("..")) {
            return "file";
        }
        return result.length() > 255 ? result.substring(0, 255) : result;
    }

    /**
     * 落盘阶段的汇总结果。
     *
     * @param sizeBytes    实际字节数
     * @param prefix       嗅探前缀字节
     * @param prefixLength 前缀有效字节数
     * @param sha256Hex    内容 sha256 十六进制摘要
     */
    private record SpooledContent(long sizeBytes, byte[] prefix, int prefixLength, String sha256Hex) {
    }
}
