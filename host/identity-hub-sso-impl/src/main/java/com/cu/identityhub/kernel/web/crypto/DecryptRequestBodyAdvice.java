package com.cu.identityhub.kernel.web.crypto;

import com.cu.identityhub.crypto.AsymmetricEncryptionService;
import com.cu.identityhub.crypto.CryptoErrors;
import com.cu.identityhub.crypto.CryptoException;
import org.springframework.core.MethodParameter;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpInputMessage;
import org.springframework.http.converter.HttpMessageConverter;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.servlet.mvc.method.annotation.RequestBodyAdvice;
import org.springframework.web.servlet.mvc.method.annotation.RequestBodyAdviceAdapter;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.lang.reflect.Method;
import java.lang.reflect.Type;
import java.nio.charset.StandardCharsets;

/**
 * 解密请求体的 {@link RequestBodyAdvice}：仅对标注 {@link DecryptRequestBody} 的控制器方法，
 * 在参数反序列化前把整个请求体按声明的逻辑密钥解密为原始 JSON 字节，失败时失败关闭且不回退明文解析。
 *
 * <p>解密过程不修改未标注端点的请求体行为，不记录密文、明文或密钥细节；错误通过统一异常处理返回
 * {@code ApiResult}，不会进入目标控制器方法。</p>
 *
 * @author kewen
 * @since 2026-12-31
 */
@ControllerAdvice
public class DecryptRequestBodyAdvice extends RequestBodyAdviceAdapter implements RequestBodyAdvice {

    /** 单个加密请求体最大字节数，防止过大请求拖垮解密与解析。 */
    static final int MAX_BODY_BYTES = 64 * 1024;

    /** 统一非对称解密服务。 */
    private final AsymmetricEncryptionService encryptionService;

    /**
     * 创建请求体解密通知。
     *
     * @param encryptionService 统一非对称解密服务
     */
    public DecryptRequestBodyAdvice(AsymmetricEncryptionService encryptionService) {
        this.encryptionService = encryptionService;
    }

    @Override
    public boolean supports(MethodParameter methodParameter, Type targetType,
                            Class<? extends HttpMessageConverter<?>> converterType) {
        return findAnnotation(methodParameter) != null;
    }

    @Override
    public HttpInputMessage beforeBodyRead(HttpInputMessage inputMessage, MethodParameter parameter,
                                           Type targetType,
                                           Class<? extends HttpMessageConverter<?>> converterType)
            throws IOException {
        DecryptRequestBody annotation = findAnnotation(parameter);
        if (annotation == null) {
            return inputMessage;
        }
        String keyName = annotation.keyName();
        // 注解漏配 keyName 是开发者配置错误而非客户端信封错误，故用 CONFIG_INVALID 与 ENVELOPE_INVALID 区分，
        // 排障时能直接定位到标注端点而不是去怀疑请求方。
        if (keyName == null || keyName.isBlank()) {
            throw new CryptoException(CryptoErrors.CONFIG_INVALID, "decrypt key name is missing");
        }
        // 先限长读流再解密：上限检查在读取中途触发，超限请求体不会被完整缓冲或送入解密运算。
        byte[] bodyBytes = readLimited(inputMessage.getBody());
        String envelope = new String(bodyBytes, StandardCharsets.UTF_8).trim();
        if (envelope.isEmpty()) {
            throw new CryptoException(CryptoErrors.ENVELOPE_INVALID, "request body is empty");
        }
        // 解密失败直接上抛、绝不回退把原字节当明文 JSON 继续绑定：回退等于给未加密请求开后门，
        // 让「标了加密注解」只是摆设。失败路径不进入目标控制器方法（见类 Javadoc）。
        String plaintext = encryptionService.decryptText(keyName, envelope);
        if (plaintext == null || plaintext.isEmpty()) {
            throw new CryptoException(CryptoErrors.ENVELOPE_INVALID, "decrypted payload is empty");
        }
        HttpHeaders headers = new HttpHeaders();
        headers.putAll(inputMessage.getHeaders());
        return new DecryptedHttpInputMessage(plaintext.getBytes(StandardCharsets.UTF_8), headers);
    }

    private DecryptRequestBody findAnnotation(MethodParameter parameter) {
        Method method = parameter.getMethod();
        if (method == null) {
            return null;
        }
        return AnnotatedElementUtils.findMergedAnnotation(method, DecryptRequestBody.class);
    }

    private byte[] readLimited(InputStream inputStream) throws IOException {
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        byte[] buffer = new byte[4096];
        int total = 0;
        int read;
        while ((read = inputStream.read(buffer)) != -1) {
            total += read;
            if (total > MAX_BODY_BYTES) {
                throw new CryptoException(CryptoErrors.ENVELOPE_INVALID, "request body is too large");
            }
            output.write(buffer, 0, read);
        }
        return output.toByteArray();
    }

    /**
     * 解密后的请求输入消息：保留原请求头，每次读取返回基于明文 JSON 字节的新流。
     *
     * @author kewen
     * @since 2026-12-31
     */
    private static final class DecryptedHttpInputMessage implements HttpInputMessage {

        /** 解密后的请求体字节。 */
        private final byte[] body;

        /** 原请求头。 */
        private final HttpHeaders headers;

        private DecryptedHttpInputMessage(byte[] body, HttpHeaders headers) {
            this.body = body;
            this.headers = headers;
        }

        @Override
        public InputStream getBody() {
            // InputStream 只能消费一次且转换器可能多次调用 getBody()：每次给新流，
            // 第二次读取拿到的仍是完整明文而不是已读空的流。
            return new ByteArrayInputStream(body);
        }

        @Override
        public HttpHeaders getHeaders() {
            return headers;
        }
    }
}
