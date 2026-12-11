package com.cu.identityhub.kernel.login.service;

import com.cu.identityhub.kernel.config.AppProperties;
import com.cu.identityhub.kernel.login.domain.SpCodePayload;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Service;

import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.Base64;

/**
 * sp_code 加解密器：把 SP 请求载荷加密为可分发给登录页的 sp_code。
 * 算法为 AES/GCM/NoPadding，输出为 Base64URL（无填充），前 12 字节为随机 IV，
 * 其后为密文与 GCM 认证标签。
 *
 * @author kewen
 * @since 2026-09-25
 */
@Service
public class SpCodeCipher {

    /** 加解密算法：AES-GCM。 */
    private static final String ALGORITHM = "AES/GCM/NoPadding";

    /** GCM 认证标签长度（位）。 */
    private static final int GCM_TAG_LENGTH = 128;

    /** IV 长度（字节），拼接在密文前一起 Base64URL 编码。 */
    private static final int IV_LENGTH = 12;

    /** AES-256 密钥，由 AppProperties.spCodeSecret 的 32 字节 UTF-8 值构造。 */
    private final SecretKeySpec secretKey;

    /** JSON 序列化器，负责 SpCodePayload 与明文的互转。 */
    private final ObjectMapper objectMapper;

    /** 安全随机数生成器，用于生成每次加密的 IV。 */
    private final SecureRandom secureRandom = new SecureRandom();

    /**
     * 校验 sp-code-secret 必须为 32 字节，然后构造 AES 密钥。
     *
     * @throws IllegalArgumentException 密钥长度不是 32 字节时抛出
     */
    public SpCodeCipher(AppProperties appProperties, ObjectMapper objectMapper) {
        byte[] keyBytes = appProperties.getSpCodeSecret().getBytes(StandardCharsets.UTF_8);
        if (keyBytes.length != 32) {
            throw new IllegalArgumentException("sp-code-secret must be exactly 32 bytes for AES-256");
        }
        this.secretKey = new SecretKeySpec(keyBytes, "AES");
        this.objectMapper = objectMapper;
    }

    /**
     * 把载荷序列化为 JSON 后加密，返回 IV + 密文的 Base64URL 字符串。
     *
     * @throws RuntimeException JSON 序列化或加密失败时抛出
     */
    public String encrypt(SpCodePayload payload) {
        try {
            String json = objectMapper.writeValueAsString(payload);
            byte[] plaintext = json.getBytes(StandardCharsets.UTF_8);

            // 每次加密使用新的随机 IV，相同明文也不会产生相同密文。
            byte[] iv = new byte[IV_LENGTH];
            secureRandom.nextBytes(iv);

            Cipher cipher = Cipher.getInstance(ALGORITHM);
            GCMParameterSpec gcmSpec = new GCMParameterSpec(GCM_TAG_LENGTH, iv);
            cipher.init(Cipher.ENCRYPT_MODE, secretKey, gcmSpec);

            // GCM 的认证标签由 doFinal 一并产出，解密时可检测密文是否被篡改。
            byte[] ciphertext = cipher.doFinal(plaintext);

            // 密文本身不携带 IV，因此把 IV 拼在前面，交给解密端拆分。
            byte[] combined = new byte[IV_LENGTH + ciphertext.length];
            System.arraycopy(iv, 0, combined, 0, IV_LENGTH);
            System.arraycopy(ciphertext, 0, combined, IV_LENGTH, ciphertext.length);

            return Base64.getUrlEncoder().withoutPadding().encodeToString(combined);
        } catch (JacksonException e) {
            throw new RuntimeException("Failed to serialize SpCodePayload to JSON", e);
        } catch (Exception e) {
            throw new RuntimeException("Failed to encrypt spCode", e);
        }
    }

    /**
     * 解密 sp_code 并反序列化为载荷；解密失败或内容被篡改时抛出 IllegalArgumentException。
     *
     * @throws IllegalArgumentException spCode 非法、解密失败或内容被篡改时抛出
     */
    public SpCodePayload decrypt(String spCode) {
        try {
            byte[] combined = Base64.getUrlDecoder().decode(spCode);
            if (combined.length < IV_LENGTH) {
                throw new IllegalArgumentException("Invalid spCode: too short");
            }

            // 按加密时的布局先拆 IV，再把剩余字节全部视为密文与认证标签。
            byte[] iv = new byte[IV_LENGTH];
            System.arraycopy(combined, 0, iv, 0, IV_LENGTH);

            byte[] ciphertext = new byte[combined.length - IV_LENGTH];
            System.arraycopy(combined, IV_LENGTH, ciphertext, 0, ciphertext.length);

            Cipher cipher = Cipher.getInstance(ALGORITHM);
            GCMParameterSpec gcmSpec = new GCMParameterSpec(GCM_TAG_LENGTH, iv);
            cipher.init(Cipher.DECRYPT_MODE, secretKey, gcmSpec);

            // 认证失败会由 doFinal 抛异常，外层统一转换为非法 spCode。
            byte[] plaintext = cipher.doFinal(ciphertext);
            String json = new String(plaintext, StandardCharsets.UTF_8);

            return objectMapper.readValue(json, SpCodePayload.class);
        } catch (Exception e) {
            throw new IllegalArgumentException("Invalid or tampered spCode: " + e.getMessage(), e);
        }
    }
}
