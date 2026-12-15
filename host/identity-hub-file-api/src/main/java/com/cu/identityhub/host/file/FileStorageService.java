package com.cu.identityhub.host.file;

import com.cu.identityhub.core.exception.BusinessException;

import java.io.IOException;
import java.util.Optional;

/**
 * 文件存储服务契约：业务方通过文件 ID 在后端写入、读取、校验与删除文件。
 *
 * <p>本服务不提供任何 HTTP 访问能力：上传接收与内容返回由业务端点在鉴权后调用本契约完成，
 * 文件 ID 本身不构成访问凭据。读取走回调式 {@link #read(long, FileStreamConsumer)}：
 * 流由服务打开并在回调结束后关闭，调用方不持有流的归属权，不存在忘记关流的可能。
 * 写入的格式与上限由业务类型策略统一裁决，内容类型以嗅探结果为准。</p>
 *
 * @author kewen
 * @since 2026-12-15
 */
public interface FileStorageService {

    /**
     * 按业务策略写入内容流并登记元数据。
     *
     * @param command 写入命令，含内容流、原始文件名、业务类型与上传者
     * @return 已存储文件视图，其 ID 即后续引用的文件 ID
     * @throws BusinessException 业务类型未配置策略、内容类型不允许、超出大小上限或存储失败时抛出
     */
    StoredFileView store(StoreFileCommand command);

    /**
     * 按文件 ID 回调式读取内容：服务打开内容流，连同文件元数据视图一起交给消费者，消费者返回后服务关闭该流。
     *
     * @param fileId   文件 ID
     * @param consumer 内容消费者；元数据与流仅在回调期间有效
     * @throws BusinessException 文件不存在或已删除、或存储读取失败时抛出
     * @throws IOException       消费者自身读写失败时原样抛出
     */
    void read(long fileId, FileStreamConsumer consumer) throws IOException;

    /**
     * 按文件 ID 查询元数据，供业务方在绑定引用前校验归属与类型。
     *
     * @param fileId 文件 ID
     * @return 元数据视图；文件不存在或已删除时返回空
     */
    Optional<StoredFileView> getMetadata(long fileId);

    /**
     * 删除文件：先使元数据失效，再回收物理内容。物理内容回收失败时只告警不抛出
     * （文件已对业务不可见，残留行留待清扫），调用方据此认为删除已生效。
     *
     * @param fileId 文件 ID
     * @throws BusinessException 文件不存在或已删除时抛出
     */
    void delete(long fileId);
}
