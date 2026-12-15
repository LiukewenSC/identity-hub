package com.cu.identityhub.host.file.internal.repository;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.cu.identityhub.host.file.internal.repository.mapper.FileBlobMapper;
import com.cu.identityhub.host.file.internal.repository.mapper.FileObjectMapper;
import org.mybatis.spring.annotation.MapperScan;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * 文件存储持久化装配：注册本模块 Mapper 扫描与文件仓储实现。
 *
 * @author kewen
 * @since 2026-12-15
 */
@Configuration(proxyBeanMethods = false)
@MapperScan(basePackages = "com.cu.identityhub.host.file.internal.repository.mapper",
        markerInterface = BaseMapper.class)
public class FilePersistenceConfiguration {

    /**
     * 创建 MyBatis 文件仓储。
     *
     * @param fileObjectMapper file_object Mapper
     * @param fileBlobMapper   file_blob Mapper
     * @return 文件仓储
     */
    @Bean
    public FileRepository fileRepository(FileObjectMapper fileObjectMapper, FileBlobMapper fileBlobMapper) {
        return new MybatisFileRepository(fileObjectMapper, fileBlobMapper);
    }
}
