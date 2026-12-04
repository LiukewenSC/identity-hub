package com.example.logindemo.config;

import com.example.logindemo.repository.UdAccountRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.CommandLineRunner;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;

/**
 * 启动数据初始化：确保 ./data 目录存在，并把种子账号的明文初始密码
 * 转换为 BCrypt 哈希（仅当当前值不是 $2a$ 哈希时）。
 *
 * @author kewen
 * @since 2026-09-25
 */
@Component
public class DataInitializer implements CommandLineRunner {

    /** 日志。 */
    private static final Logger log = LoggerFactory.getLogger(DataInitializer.class);

    /** 用户账号仓储。 */
    private final UdAccountRepository udAccountRepository;

    public DataInitializer(UdAccountRepository udAccountRepository) {
        this.udAccountRepository = udAccountRepository;
    }

    /** 应用启动后执行：创建数据目录并初始化种子账号密码。 */
    @Override
    public void run(String... args) {
        ensureDataDirectory();
        initializePasswords();
    }

    /** 确保 ./data 目录存在；创建失败只记录警告，不阻断启动。 */
    private void ensureDataDirectory() {
        Path dataDir = Paths.get("./data");
        if (!Files.exists(dataDir)) {
            try {
                Files.createDirectories(dataDir);
                log.info("Created data directory: {}", dataDir.toAbsolutePath());
            } catch (IOException e) {
                log.warn("Failed to create data directory: {}", e.getMessage());
            }
        }
    }

    /** 为 admin（admin123）与 user1（password1）写入 BCrypt 哈希；已是哈希则跳过。 */
    private void initializePasswords() {
        BCryptPasswordEncoder encoder = new BCryptPasswordEncoder();

        udAccountRepository.findByUsername("admin").ifPresent(account -> {
            if (!account.getPasswordHash().startsWith("$2a$")) {
                String hash = encoder.encode("admin123");
                udAccountRepository.updatePasswordHash(account.getUuid(), hash);
                log.info("Initialized password hash for user: admin");
            }
        });

        udAccountRepository.findByUsername("user1").ifPresent(account -> {
            if (!account.getPasswordHash().startsWith("$2a$")) {
                String hash = encoder.encode("password1");
                udAccountRepository.updatePasswordHash(account.getUuid(), hash);
                log.info("Initialized password hash for user: user1");
            }
        });
    }
}
