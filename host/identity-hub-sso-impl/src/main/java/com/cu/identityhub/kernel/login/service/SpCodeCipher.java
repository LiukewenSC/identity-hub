package com.cu.identityhub.kernel.login.service;

import com.cu.identityhub.crypto.CryptoException;
import com.cu.identityhub.crypto.SymmetricEncryptionService;
import com.cu.identityhub.kernel.login.domain.SpCodePayload;
import org.springframework.stereotype.Service;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;

/**
 * sp_code 加解密器：把 SP 请求载荷序列化为 JSON 后，委托宿主统一加密服务以逻辑密钥
 * {@code sp-code} 加密为自描述信封；解密时反向还原载荷。
 *
 * <p>密文格式、算法与密钥版本由统一加密域负责，密钥缺失或非法由密钥环按 required 语义阻断启动；
 * 解密失败统一抛出固定文案的 {@link IllegalArgumentException}，不泄露密文、明文或底层异常细节。</p>
 *
 * @author kewen
 * @since 2026-09-25
 */
@Service
public class SpCodeCipher {

    /** 统一加密域中 sp_code 使用的逻辑密钥名。 */
    public static final String KEY_NAME = "sp-code";

    /** 宿主统一加密服务。 */
    private final SymmetricEncryptionService encryptionService;

    /** JSON 序列化器，负责 SpCodePayload 与明文的互转。 */
    private final ObjectMapper objectMapper;

    /**
     * 创建 sp_code 加解密器。
     *
     * @param encryptionService 宿主统一加密服务
     * @param objectMapper      JSON 序列化器
     */
    public SpCodeCipher(SymmetricEncryptionService encryptionService, ObjectMapper objectMapper) {
        this.encryptionService = encryptionService;
        this.objectMapper = objectMapper;
    }

    /**
     * 把载荷序列化为 JSON 后委托统一加密服务加密。
     *
     * @param payload SP 请求载荷
     * @return 自描述密文信封
     * @throws RuntimeException JSON 序列化或加密失败时抛出
     */
    public String encrypt(SpCodePayload payload) {
        try {
            String json = objectMapper.writeValueAsString(payload);
            return encryptionService.encryptText(KEY_NAME, json);
        } catch (JacksonException e) {
            // 加密侧是服务端内部故障，保留 cause 便于定位序列化/密钥配置问题；
            // 这与解密侧吞掉 cause 相反——解密输入来自不可信请求，细节不能外泄（见 decrypt）。
            throw new RuntimeException("Failed to serialize SpCodePayload to JSON", e);
        } catch (CryptoException e) {
            throw new RuntimeException("Failed to encrypt spCode", e);
        }
    }

    /**
     * 解密信封并反序列化为载荷；任何失败都转换为固定文案的非法主题异常。
     *
     * @param spCode 自描述密文信封
     * @return SP 请求载荷
     * @throws IllegalArgumentException spCode 非法、解密失败、内容被篡改或 JSON 非法时抛出
     */
    public SpCodePayload decrypt(String spCode) {
        try {
            String json = encryptionService.decryptText(KEY_NAME, spCode);
            return objectMapper.readValue(json, SpCodePayload.class);
        } catch (Exception e) {
            // 一律固定文案且不附 cause：解密失败、篡改、JSON 非法对外不可区分，
            // 附带底层异常会把失败细节（乃至密文片段）带进响应/日志，成为篡改尝试的探测预言机。
            throw new IllegalArgumentException("Invalid or tampered spCode");
        }
    }
}
