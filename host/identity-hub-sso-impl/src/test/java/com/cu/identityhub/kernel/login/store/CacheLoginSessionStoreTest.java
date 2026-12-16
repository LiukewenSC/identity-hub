package com.cu.identityhub.kernel.login.store;

import static org.assertj.core.api.Assertions.assertThat;

import com.cu.identityhub.cache.CacheKeyFactory;
import com.cu.identityhub.core.cache.CacheKeyHasher;
import com.cu.identityhub.cache.InMemoryCache;
import com.cu.identityhub.core.cache.CacheEntry;
import com.cu.identityhub.kernel.config.AppProperties;
import com.cu.identityhub.kernel.login.domain.LoginSession;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.ObjectMapper;

/**
 * 验证登录会话缓存的 revision CAS 契约：错误 revision 拒绝、正确 revision 替换、
 * 替换后旧 revision 失效（防并发覆盖）。
 *
 * @author kewen
 * @since 2026-12-16
 */
class CacheLoginSessionStoreTest {

    /** 被测缓存会话 Store（内存缓存实现）。 */
    private CacheLoginSessionStore store;

    /** 内存缓存实例，测试后关闭。 */
    private InMemoryCache cache;

    @BeforeEach
    void setUp() {
        cache = new InMemoryCache(new ObjectMapper(), 1000);
        AppProperties properties = new AppProperties();
        properties.setSessionTtlSeconds(7200);
        store = new CacheLoginSessionStore(cache, new CacheKeyFactory("ih"),
                new CacheKeyHasher(""), properties);
    }

    @AfterEach
    void tearDown() {
        cache.close();
    }

    @Test
    void updateRequiresMatchingRevision() {
        store.save(session("SS_1", "old-name"));
        CacheEntry<LoginSession> entry = store.findById("SS_1").orElseThrow();

        LoginSession forged = entry.value();
        forged.setUsername("forged");
        assertThat(store.update(forged, "not-the-revision")).isFalse();
        // 冲突的旧 revision 不得覆盖任何字段。
        assertThat(store.findById("SS_1").orElseThrow().value().getUsername())
                .isEqualTo("old-name");
    }

    @Test
    void updateWithReadRevisionReplacesAndRotatesRevision() {
        store.save(session("SS_1", "old-name"));
        CacheEntry<LoginSession> entry = store.findById("SS_1").orElseThrow();

        LoginSession updated = entry.value();
        updated.setUsername("new-name");
        updated.setFinishAuthIds(List.of("password", "sms-code"));
        assertThat(store.update(updated, entry.revision())).isTrue();

        CacheEntry<LoginSession> fresh = store.findById("SS_1").orElseThrow();
        assertThat(fresh.value().getUsername()).isEqualTo("new-name");
        assertThat(fresh.value().getFinishAuthIds()).containsExactly("password", "sms-code");
        // 替换成功后旧 revision 立即失效，不能复用完成第二次覆盖。
        assertThat(store.update(fresh.value(), entry.revision())).isFalse();
    }

    @Test
    void touchExtendsExpiryOnlyWithMatchingRevision() {
        store.save(session("SS_1", "name"));
        CacheEntry<LoginSession> entry = store.findById("SS_1").orElseThrow();
        long newExpiresAt = Instant.now().getEpochSecond() + 7200;

        LoginSession touched = entry.value();
        touched.setTouchTime(Instant.now().getEpochSecond());
        touched.setExpiresAt(newExpiresAt);
        assertThat(store.touch(touched, "stale")).isFalse();
        assertThat(store.touch(touched, entry.revision())).isTrue();
        assertThat(store.findById("SS_1").orElseThrow().value().getExpiresAt())
                .isEqualTo(newExpiresAt);
    }

    @Test
    void findByIdReturnsEmptyForMissingSession() {
        assertThat(store.findById("SS_missing")).isEqualTo(Optional.empty());
    }

    /** 构造一个未过期会话。 */
    private LoginSession session(String sessionId, String username) {
        long now = Instant.now().getEpochSecond();
        LoginSession session = new LoginSession();
        session.setSessionId(sessionId);
        session.setUserId(42L);
        session.setUsername(username);
        session.setCreatedAt(now);
        session.setExpiresAt(now + 7200);
        return session;
    }
}
