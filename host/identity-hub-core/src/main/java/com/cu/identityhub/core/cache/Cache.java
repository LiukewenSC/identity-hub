package com.cu.identityhub.core.cache;

import java.time.Instant;
import java.util.Optional;

/**
 * 统一缓存 SPI：为流程状态提供带绝对过期时间与单键原子操作的短期存储契约。
 *
 * <p>实现只保证单个 key 的原子性，不承诺跨 key 事务。流程状态只能因 TTL 到期或显式删除
 * 而消失，不得因容量压力被静默淘汰。</p>
 *
 * @author kewen
 * @since 2026-12-08
 */
public interface Cache {

    /**
     * 读取未过期的缓存值。
     *
     * @param key 缓存 key
     * @param type 值类型
     * @param <T> 值类型
     * @return 值及其 revision；不存在或已过期时返回空
     */
    <T> Optional<CacheEntry<T>> get(String key, Class<T> type);

    /**
     * 写入缓存值并设置绝对过期时间。
     *
     * @param key 缓存 key
     * @param value 缓存值
     * @param expiresAt 绝对过期时间
     * @param <T> 值类型
     * @return 写入后的值及新的 revision
     */
    <T> CacheEntry<T> put(String key, T value, Instant expiresAt);

    /**
     * 仅当 revision 匹配时原子替换缓存值（乐观锁 CAS）。
     *
     * <p>标准用法是「读—改—CAS 写」：先用 {@link #get(String, Class)} 读取快照并保留
     * {@link CacheEntry#revision()}，在快照副本上完成修改后，把该 revision 作为
     * {@code expectedRevision} 传回本方法。并发修改同一 key 时只有一个调用能成功，其余调用
     * 返回 {@code false}；调用方据此决定有界重读重试还是直接失败，不能无限重试。</p>
     *
     * <p>使用约束：</p>
     * <ul>
     *   <li>revision 必须来自同一次读取（{@code get}）或写入（{@code put}）的返回值；
     *       替换成功后实现会生成新的 revision，旧 revision 立即失效，不能复用。</li>
     *   <li>返回 {@code false} 统一表示 key 不存在、已过期或 revision 不匹配，调用方无法区分；
     *       本方法不会创建 key，新建请使用 {@link #put(String, Object, Instant)} 或
     *       {@link #putIfAbsent(String, Object, Instant)}。</li>
     *   <li>替换成功后条目的过期时间变更为 {@code expiresAt}；该参数是绝对时间，不是 TTL 增量。</li>
     *   <li>缓存值按实现保存为序列化快照，直接修改 {@code get} 返回的对象不会写回，必须再次调用
     *       本方法；只保证单 key 原子性，不提供跨 key 事务。</li>
     * </ul>
     *
     * <p>示例：</p>
     * <pre>{@code
     * CacheEntry<LoginState> entry = cache.get(key, LoginState.class).orElseThrow();
     * LoginState state = entry.value();
     * state.setStage(nextStage);
     * if (!cache.replace(key, entry.revision(), state, state.getExpiresAt())) {
     *     // 冲突：该状态已被其他请求修改，按业务决定有界重试或失败
     * }
     * }</pre>
     *
     * @param key 缓存 key
     * @param expectedRevision 期望的 revision，必须来自读取该值时的 {@link CacheEntry#revision()}
     * @param value 新值；值需可被实现序列化，修改原对象后必须通过本方法显式写回
     * @param expiresAt 替换成功后的绝对过期时间；通常应晚于当前时间，传入过去时间会立即过期
     * @return 替换成功返回 true；key 不存在、已过期或 revision 不匹配返回 false
     * @throws CacheException 缓存不可用或值序列化失败时抛出；调用方不得把异常当作未命中处理
     */
    boolean replace(String key, String expectedRevision, Object value, Instant expiresAt);

    /**
     * 显式删除缓存值。
     *
     * @param key 缓存 key
     * @return 删除成功返回 true；不存在或已过期返回 false
     */
    boolean delete(String key);

    /**
     * 原子读取并删除缓存值，最多成功返回一次。
     *
     * @param key 缓存 key
     * @param type 值类型
     * @param <T> 值类型
     * @return 被删除的值；不存在或已过期时返回空
     */
    <T> Optional<T> getAndDelete(String key, Class<T> type);

    /**
     * 仅当 key 不存在时写入缓存值。
     *
     * @param key 缓存 key
     * @param value 缓存值
     * @param expiresAt 绝对过期时间
     * @return 写入成功返回 true；key 已存在返回 false
     */
    boolean putIfAbsent(String key, Object value, Instant expiresAt);

    /**
     * 原子累加计数器。key 不存在时以 delta 初始化并设置过期时间；已存在时保留原过期时间。
     *
     * @param key 缓存 key
     * @param delta 增量
     * @param expiresAt key 不存在时的绝对过期时间
     * @return 累加后的值
     */
    long increment(String key, long delta, Instant expiresAt);

    /**
     * 修改缓存条目的绝对过期时间。
     *
     * @param key 缓存 key
     * @param expiresAt 新的绝对过期时间
     * @return 修改成功返回 true；不存在或已过期返回 false
     */
    boolean expireAt(String key, Instant expiresAt);
}
