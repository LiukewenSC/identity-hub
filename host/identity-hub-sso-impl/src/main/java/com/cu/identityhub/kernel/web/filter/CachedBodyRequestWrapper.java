package com.cu.identityhub.kernel.web.filter;

import jakarta.servlet.ReadListener;
import jakarta.servlet.ServletInputStream;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletRequestWrapper;

import java.io.BufferedReader;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStreamReader;

/**
 * 可重复读取请求体的 HttpServletRequest 包装：构造时一次性缓存 body，
 * 每次 getInputStream/getReader 都返回基于缓存的新流。
 *
 * @author kewen
 * @since 2026-09-25
 */
public class CachedBodyRequestWrapper extends HttpServletRequestWrapper {

    /** 构造时缓存的原始请求体字节。 */
    private final byte[] cachedBody;

    /**
     * 读取并缓存原始请求体。
     *
     * @throws IOException 读取请求体失败时抛出
     */
    public CachedBodyRequestWrapper(HttpServletRequest request) throws IOException {
        super(request);
        this.cachedBody = request.getInputStream().readAllBytes();
    }

    /** 每次调用返回一个基于缓存的新 ServletInputStream。 */
    @Override
    public ServletInputStream getInputStream() {
        // 每次读取都从缓存开头创建新流，前一次解析不会耗尽下一次读取。
        ByteArrayInputStream bais = new ByteArrayInputStream(cachedBody);
        return new ServletInputStream() {
            @Override
            public boolean isFinished() {
                return bais.available() == 0;
            }

            @Override
            public boolean isReady() {
                return true;
            }

            @Override
            public void setReadListener(ReadListener readListener) {
                // 缓存请求体无需实现读监听器
            }

            @Override
            public int read() {
                return bais.read();
            }
        };
    }

    @Override
    public BufferedReader getReader() {
        return new BufferedReader(new InputStreamReader(getInputStream()));
    }

    /** 返回缓存的原始请求体字节。 */
    public byte[] getCachedBody() {
        return cachedBody;
    }
}
