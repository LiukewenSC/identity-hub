package com.cu.identityhub.host.file;

import java.io.IOException;
import java.io.InputStream;

/**
 * 文件内容消费者：由文件服务在打开内容流后回调，回调返回后服务保证关闭该流。
 *
 * <p>流的归属在服务侧，调用方不得把流保存到回调之外继续使用，也无需（不能）负责关流。
 * 回调同时收到文件元数据视图，消费逻辑（如按原始名落盘、按类型分发解析）无需再查一次元数据；
 * 消费失败抛出的 IOException 由服务原样上抛。</p>
 *
 * @author kewen
 * @since 2026-12-15
 */
@FunctionalInterface
public interface FileStreamConsumer {

    /**
     * 消费已打开的内容流；流在本次回调返回后即关闭。
     *
     * @param file  文件元数据视图（类型、大小、摘要、原始文件名等）
     * @param input 已打开的内容流，仅在本次回调期间有效
     * @throws IOException 消费失败时抛出，由调用方决定处理方式
     */
    void accept(StoredFileView file, InputStream input) throws IOException;
}
