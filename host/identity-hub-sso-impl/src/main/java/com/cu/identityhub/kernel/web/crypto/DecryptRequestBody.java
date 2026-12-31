package com.cu.identityhub.kernel.web.crypto;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 请求体解密注解：标记在控制器 {@code @RequestBody} 方法上，声明该方法只接受由指定逻辑密钥加密的
 * {@code iha1} 信封请求体，并在反序列化前还原为原始 JSON。仅用于自有 JSON API，标准协议端点不得标注。
 *
 * @author kewen
 * @since 2026-12-31
 */
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
@Documented
public @interface DecryptRequestBody {

    /**
     * 用于解密的非对称逻辑密钥名。
     *
     * @return 逻辑密钥名，不能为空
     */
    String keyName();
}
