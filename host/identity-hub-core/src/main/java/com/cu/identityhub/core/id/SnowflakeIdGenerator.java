package com.cu.identityhub.core.id;

import java.util.Objects;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.LockSupport;
import java.util.function.LongSupplier;

/**
 * 轻量雪花 ID 生成器：41 位毫秒时间戳、5 位数据中心、5 位 worker、
 * 12 位序列，单节点每毫秒最多 4096 个 ID。
 *
 * <p>多实例部署必须为每个实例分配不同的 worker/datacenter 组合。
 * 时钟回拨分级处理：小回拨（不超过 {@link #MAX_CLOCK_BACKWARD_MS} 毫秒）有界等待
 * 时钟追平，大回拨直接失败；同毫秒序列溢出时同样有界等待下一毫秒，等待不使用
 * 无界忙等，超阈值抛错，避免时钟异常时线程无限空转或生成乱序 ID。</p>
 *
 * @author kewen
 * @since 2026-12-09
 */
public final class SnowflakeIdGenerator {

    private static final long EPOCH = 1704067200000L;
    private static final long WORKER_ID_BITS = 5L;
    private static final long DATACENTER_ID_BITS = 5L;
    private static final long SEQUENCE_BITS = 12L;
    private static final long MAX_WORKER_ID = ~(-1L << WORKER_ID_BITS);
    private static final long MAX_DATACENTER_ID = ~(-1L << DATACENTER_ID_BITS);
    private static final long SEQUENCE_MASK = ~(-1L << SEQUENCE_BITS);
    private static final long WORKER_ID_SHIFT = SEQUENCE_BITS;
    private static final long DATACENTER_ID_SHIFT = SEQUENCE_BITS + WORKER_ID_BITS;
    private static final long TIMESTAMP_SHIFT = SEQUENCE_BITS + WORKER_ID_BITS + DATACENTER_ID_BITS;

    /** 可等待追平的最大时钟回拨毫秒数；超过该值视为时钟异常，直接拒绝发号。 */
    private static final long MAX_CLOCK_BACKWARD_MS = 10L;

    /** 等待时钟前进的最长纳秒数（100 毫秒）；溢出与小回拨等待共用该上界。 */
    private static final long MAX_WAIT_NANOS = TimeUnit.MILLISECONDS.toNanos(100L);

    /** 等待轮询的驻留时长（0.1 毫秒），避免忙等耗尽 CPU。 */
    private static final long PARK_NANOS = 100_000L;

    /** 工作节点标识，0-31。 */
    private final long workerId;

    /** 数据中心标识，0-31。 */
    private final long datacenterId;

    /** 毫秒时钟来源；生产使用系统时钟，测试可注入假时钟。 */
    private final LongSupplier clock;

    /** 当前毫秒内的序列号。 */
    private long sequence;

    /** 上一次发号的时间戳（毫秒）；-1 表示尚未发号。 */
    private long lastTimestamp = -1L;

    /**
     * 创建工作节点生成器。
     *
     * @param workerId     工作节点标识，0-31
     * @param datacenterId 数据中心标识，0-31
     * @throws IllegalArgumentException worker 或 datacenter 超出 0-31
     */
    public SnowflakeIdGenerator(long workerId, long datacenterId) {
        this(workerId, datacenterId, System::currentTimeMillis);
    }

    /**
     * 使用指定时钟创建工作节点生成器，仅供测试注入假时钟确定性复现回拨与溢出。
     *
     * @param workerId     工作节点标识，0-31
     * @param datacenterId 数据中心标识，0-31
     * @param clock        毫秒时钟来源，不能为 null
     * @throws IllegalArgumentException worker 或 datacenter 超出 0-31
     * @throws NullPointerException     时钟为 null 时抛出
     */
    SnowflakeIdGenerator(long workerId, long datacenterId, LongSupplier clock) {
        if (workerId < 0 || workerId > MAX_WORKER_ID) {
            throw new IllegalArgumentException("workerId must be between 0 and " + MAX_WORKER_ID);
        }
        if (datacenterId < 0 || datacenterId > MAX_DATACENTER_ID) {
            throw new IllegalArgumentException("datacenterId must be between 0 and " + MAX_DATACENTER_ID);
        }
        this.workerId = workerId;
        this.datacenterId = datacenterId;
        this.clock = Objects.requireNonNull(clock, "clock must not be null");
    }

    /**
     * 生成下一个雪花 ID。
     *
     * @return 正的 64 位雪花 ID
     * @throws IllegalStateException 检测到时钟大回拨，或等待时钟前进超过阈值
     */
    public synchronized long nextId() {
        long timestamp = clock.getAsLong();
        if (timestamp < lastTimestamp) {
            long backwardMs = lastTimestamp - timestamp;
            if (backwardMs > MAX_CLOCK_BACKWARD_MS) {
                // 大回拨多为时钟被人为调整，等待追平可能很久且仍可能乱序，直接拒绝。
                throw new IllegalStateException(
                        "Clock moved backwards. Refusing to generate id for "
                                + backwardMs + " milliseconds");
            }
            // 小回拨多为 NTP 微调：有界等待时钟追平到上次时间戳，再按同毫秒规则续序列。
            timestamp = waitUntilAtLeast(lastTimestamp);
        }
        if (timestamp == lastTimestamp) {
            sequence = (sequence + 1) & SEQUENCE_MASK;
            if (sequence == 0) {
                timestamp = waitNextMillis(lastTimestamp);
            }
        } else {
            sequence = 0L;
        }
        lastTimestamp = timestamp;
        return ((timestamp - EPOCH) << TIMESTAMP_SHIFT)
                | (datacenterId << DATACENTER_ID_SHIFT)
                | (workerId << WORKER_ID_SHIFT)
                | sequence;
    }

    /**
     * 等待时钟进入下一毫秒。
     *
     * @param lastTimestamp 上一次发号的时间戳
     * @return 严格大于上次时间戳的时钟读数
     * @throws IllegalStateException 等待超过上界时钟仍未前进时抛出
     */
    private long waitNextMillis(long lastTimestamp) {
        return waitUntilAtLeast(lastTimestamp + 1L);
    }

    /**
     * 有界等待时钟至少达到目标时刻：每轮短驻留后复读时钟，超过上界抛错。
     * 用真实纳秒时钟计算截止时刻而非假时钟毫秒数，保证假时钟不动时也会收敛。
     *
     * @param target 目标时间戳（毫秒，含）
     * @return 至少达到目标的时钟读数
     * @throws IllegalStateException 等待超过上界目标仍未达到时抛出
     */
    private long waitUntilAtLeast(long target) {
        long deadlineNanos = System.nanoTime() + MAX_WAIT_NANOS;
        long timestamp = clock.getAsLong();
        while (timestamp < target) {
            if (System.nanoTime() - deadlineNanos >= 0L) {
                throw new IllegalStateException(
                        "Timed out waiting for clock to advance to " + target + " milliseconds");
            }
            // parkNanos 短驻留代替忙等，唤醒后立即复读时钟；被中断时同样在上界内收敛。
            LockSupport.parkNanos(PARK_NANOS);
            timestamp = clock.getAsLong();
        }
        return timestamp;
    }
}
