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

@Component
public class DataInitializer implements CommandLineRunner {

    private static final Logger log = LoggerFactory.getLogger(DataInitializer.class);

    private final UdAccountRepository udAccountRepository;

    public DataInitializer(UdAccountRepository udAccountRepository) {
        this.udAccountRepository = udAccountRepository;
    }

    @Override
    public void run(String... args) {
        ensureDataDirectory();
        initializePasswords();
    }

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
