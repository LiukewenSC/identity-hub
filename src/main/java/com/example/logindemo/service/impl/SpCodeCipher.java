package com.example.logindemo.service.impl;

import com.example.logindemo.config.AppProperties;
import com.example.logindemo.model.SpCodePayload;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Service;

import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.Base64;

@Service
public class SpCodeCipher {

    private static final String ALGORITHM = "AES/GCM/NoPadding";
    private static final int GCM_TAG_LENGTH = 128;
    private static final int IV_LENGTH = 12;

    private final SecretKeySpec secretKey;
    private final ObjectMapper objectMapper;
    private final SecureRandom secureRandom = new SecureRandom();

    public SpCodeCipher(AppProperties appProperties, ObjectMapper objectMapper) {
        byte[] keyBytes = appProperties.getSpCodeSecret().getBytes(StandardCharsets.UTF_8);
        if (keyBytes.length != 32) {
            throw new IllegalArgumentException("sp-code-secret must be exactly 32 bytes for AES-256");
        }
        this.secretKey = new SecretKeySpec(keyBytes, "AES");
        this.objectMapper = objectMapper;
    }

    public String encrypt(SpCodePayload payload) {
        try {
            String json = objectMapper.writeValueAsString(payload);
            byte[] plaintext = json.getBytes(StandardCharsets.UTF_8);

            byte[] iv = new byte[IV_LENGTH];
            secureRandom.nextBytes(iv);

            Cipher cipher = Cipher.getInstance(ALGORITHM);
            GCMParameterSpec gcmSpec = new GCMParameterSpec(GCM_TAG_LENGTH, iv);
            cipher.init(Cipher.ENCRYPT_MODE, secretKey, gcmSpec);

            byte[] ciphertext = cipher.doFinal(plaintext);

            byte[] combined = new byte[IV_LENGTH + ciphertext.length];
            System.arraycopy(iv, 0, combined, 0, IV_LENGTH);
            System.arraycopy(ciphertext, 0, combined, IV_LENGTH, ciphertext.length);

            return Base64.getUrlEncoder().withoutPadding().encodeToString(combined);
        } catch (JsonProcessingException e) {
            throw new RuntimeException("Failed to serialize SpCodePayload to JSON", e);
        } catch (Exception e) {
            throw new RuntimeException("Failed to encrypt spCode", e);
        }
    }

    public SpCodePayload decrypt(String spCode) {
        try {
            byte[] combined = Base64.getUrlDecoder().decode(spCode);
            if (combined.length < IV_LENGTH) {
                throw new IllegalArgumentException("Invalid spCode: too short");
            }

            byte[] iv = new byte[IV_LENGTH];
            System.arraycopy(combined, 0, iv, 0, IV_LENGTH);

            byte[] ciphertext = new byte[combined.length - IV_LENGTH];
            System.arraycopy(combined, IV_LENGTH, ciphertext, 0, ciphertext.length);

            Cipher cipher = Cipher.getInstance(ALGORITHM);
            GCMParameterSpec gcmSpec = new GCMParameterSpec(GCM_TAG_LENGTH, iv);
            cipher.init(Cipher.DECRYPT_MODE, secretKey, gcmSpec);

            byte[] plaintext = cipher.doFinal(ciphertext);
            String json = new String(plaintext, StandardCharsets.UTF_8);

            return objectMapper.readValue(json, SpCodePayload.class);
        } catch (Exception e) {
            throw new IllegalArgumentException("Invalid or tampered spCode: " + e.getMessage(), e);
        }
    }
}
