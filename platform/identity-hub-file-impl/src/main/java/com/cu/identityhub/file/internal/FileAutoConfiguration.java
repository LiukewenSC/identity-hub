package com.cu.identityhub.file.internal;

import com.cu.identityhub.core.id.SnowflakeIdGenerator;
import com.cu.identityhub.file.FileStorageService;
import com.cu.identityhub.file.internal.DefaultFileStorageService;
import com.cu.identityhub.file.internal.config.FileProperties;
import com.cu.identityhub.file.internal.config.FileStorageGuard;
import com.cu.identityhub.file.internal.repository.FilePersistenceConfiguration;
import com.cu.identityhub.file.internal.repository.FileRepository;
import com.cu.identityhub.file.internal.storage.DatabaseBlobStorage;
import com.cu.identityhub.file.internal.storage.FileBlobStorageRegistry;
import com.cu.identityhub.file.internal.storage.FilePolicyResolver;
import com.cu.identityhub.file.internal.storage.LocalBlobStorage;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.core.env.Environment;

import java.nio.file.Path;

/**
 * 文件存储自动装配：配置绑定、启动守卫、三种后端适配与文件服务契约实现。
 *
 * @author kewen
 * @since 2026-12-15
 */
@AutoConfiguration(afterName = "com.baomidou.mybatisplus.autoconfigure.MybatisPlusAutoConfiguration")
@EnableConfigurationProperties(FileProperties.class)
@Import(FilePersistenceConfiguration.class)
public class FileAutoConfiguration {

    /**
     * 创建文件存储启动守卫。
     *
     * @param properties  文件存储配置
     * @param environment 运行环境
     * @return 启动守卫
     */
    @Bean
    @ConditionalOnMissingBean(FileStorageGuard.class)
    public FileStorageGuard fileStorageGuard(FileProperties properties, Environment environment) {
        return new FileStorageGuard(properties, environment);
    }

    /**
     * 创建业务策略解析器。
     *
     * @param properties 文件存储配置
     * @return 策略解析器
     */
    @Bean
    @ConditionalOnMissingBean(FilePolicyResolver.class)
    public FilePolicyResolver filePolicyResolver(FileProperties properties) {
        return new FilePolicyResolver(properties);
    }

    /**
     * 创建 database 后端适配器。
     *
     * @param repository  文件仓储
     * @param idGenerator 雪花 ID 生成器
     * @param properties  文件存储配置
     * @return database 适配器
     */
    @Bean
    @ConditionalOnMissingBean(DatabaseBlobStorage.class)
    public DatabaseBlobStorage databaseBlobStorage(FileRepository repository,
                                                   SnowflakeIdGenerator idGenerator,
                                                   FileProperties properties) {
        return new DatabaseBlobStorage(repository, idGenerator, properties);
    }

    /**
     * 创建 local 后端适配器。
     *
     * @param properties 文件存储配置
     * @return local 适配器
     */
    @Bean
    @ConditionalOnMissingBean(LocalBlobStorage.class)
    public LocalBlobStorage localBlobStorage(FileProperties properties) {
        return new LocalBlobStorage(Path.of(properties.getLocal().getBasePath()));
    }

    /**
     * 创建存储适配器注册表（激活后端决定新写入，读取按行分发）。
     *
     * @param properties      文件存储配置
     * @param databaseStorage database 适配器
     * @param localStorage    local 适配器
     * @return 注册表
     */
    @Bean
    @ConditionalOnMissingBean(FileBlobStorageRegistry.class)
    public FileBlobStorageRegistry fileBlobStorageRegistry(FileProperties properties,
                                                           DatabaseBlobStorage databaseStorage,
                                                           LocalBlobStorage localStorage) {
        return new FileBlobStorageRegistry(properties, databaseStorage, localStorage);
    }

    /**
     * 创建文件存储服务契约实现。
     *
     * @param repository     文件仓储
     * @param policyResolver 策略解析器
     * @param registry       存储适配器注册表
     * @param idGenerator    雪花 ID 生成器
     * @return 文件存储服务
     */
    @Bean
    @ConditionalOnBean(FileRepository.class)
    @ConditionalOnMissingBean(FileStorageService.class)
    public FileStorageService fileStorageService(FileRepository repository,
                                                 FilePolicyResolver policyResolver,
                                                 FileBlobStorageRegistry registry,
                                                 SnowflakeIdGenerator idGenerator) {
        return new DefaultFileStorageService(repository, policyResolver, registry, idGenerator);
    }
}
