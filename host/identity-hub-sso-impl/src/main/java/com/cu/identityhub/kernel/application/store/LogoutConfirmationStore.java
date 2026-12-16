package com.cu.identityhub.kernel.application.store;

import com.cu.identityhub.cache.CacheKeyFactory;
import com.cu.identityhub.core.cache.CacheKeyHasher;
import com.cu.identityhub.cache.PrefixedCache;
import com.cu.identityhub.core.cache.Cache;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.Base64;
import java.util.Optional;
import org.springframework.stereotype.Component;

/**
 * 登出确认令牌 Store：确认页渲染时签发随机令牌，缓存键为令牌的 SHA-256 摘要，
 * 值为会话与登出参数的绑定摘要；提交确认时以 getAndDelete 一次性消费。
 *
 * <p>确认事实只能由本 Store 的签发产生：客户端提交的任何字面标记都不查此 Store，
 * 因此永远不能单独构成已确认；令牌被消费（无论绑定是否匹配）后不可重放。</p>
 *
 * @author kewen
 * @since 2026-12-16
 */
@Component
public class LogoutConfirmationStore {

    /** 确认令牌有效期（秒）：确认页停留过久应重新发起登出并重新校验参数。 */
    private static final long CONFIRMATION_TTL_SECONDS = 300L;

    /** 生成不可预测的确认令牌。 */
    private static final SecureRandom SECURE_RANDOM = new SecureRandom();

    /** 绑定 sso:logout-confirmation 命名空间的缓存视图。 */
    private final PrefixedCache cache;

    /** 令牌与会话标识摘要工具。 */
    private final CacheKeyHasher hasher;

    /**
     * 构造确认令牌 Store。
     *
     * @param cache       底层缓存
     * @param keyFactory  key 工厂
     * @param hasher      摘要工具
     */
    public LogoutConfirmationStore(Cache cache, CacheKeyFactory keyFactory, CacheKeyHasher hasher) {
        this.cache = keyFactory.scoped(cache, "sso", "logout-confirmation", "0", "v1");
        this.hasher = hasher;
    }

    /**
     * 签发一次性确认令牌并绑定当前会话与登出参数摘要。
     *
     * @param sessionId      当前登录会话标识（可为 null，按无会话绑定）
     * @param parametersHash 登出参数摘要（十六进制）
     * @return 原始令牌（仅应出现在确认页表单中，缓存中只存其 SHA-256）
     */
    public String issue(String sessionId, String parametersHash) {
        byte[] tokenBytes = new byte[32];
        SECURE_RANDOM.nextBytes(tokenBytes);
        String token = Base64.getUrlEncoder().withoutPadding().encodeToString(tokenBytes);
        LogoutConfirmationBinding binding = new LogoutConfirmationBinding(
                hasher.sha256(sessionId == null ? "" : sessionId), parametersHash);
        cache.put(hasher.sha256(token), binding,
                Instant.now().plusSeconds(CONFIRMATION_TTL_SECONDS));
        return token;
    }

    /**
     * 一次性消费确认令牌：原子读取并删除，绑定摘要全部一致才算确认成立。
     * 令牌不存在、已过期或已被消费时返回 false；摘要不一致同样返回 false
     * 且令牌已被删除，参数被篡改后也不能用同一令牌重试蒙混。
     *
     * @param token          客户端提交的原始令牌
     * @param sessionId      当前登录会话标识（可为 null）
     * @param parametersHash 本次提交的登出参数摘要（十六进制）
     * @return 绑定完全匹配返回 true
     */
    public boolean consume(String token, String sessionId, String parametersHash) {
        if (token == null || token.isBlank()) {
            return false;
        }
        Optional<LogoutConfirmationBinding> binding = cache.getAndDelete(
                hasher.sha256(token), LogoutConfirmationBinding.class);
        if (binding.isEmpty()) {
            return false;
        }
        LogoutConfirmationBinding value = binding.get();
        String expectedSessionHash = hasher.sha256(sessionId == null ? "" : sessionId);
        return expectedSessionHash.equals(value.getSessionIdHash())
                && parametersHash != null
                && parametersHash.equals(value.getParametersHash());
    }
}
