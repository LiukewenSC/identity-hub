package com.cu.identityhub.core.id;

import org.junit.jupiter.api.Test;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashSet;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.function.LongSupplier;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 雪花生成器测试：注入队列假时钟确定性复现小回拨等待、大回拨拒绝、
 * 序列溢出等待与等待超时，不依赖真实时钟抖动。
 *
 * @author kewen
 * @since 2026-12-16
 */
class SnowflakeIdGeneratorTest {

    /** 假时钟基点（毫秒），位于生成器纪元之后。 */
    private static final long BASE = 1704067200000L + 86_400_000L;

    /** 时间戳位宽：41 位时间戳左移 22 位。 */
    private static final int TIMESTAMP_SHIFT = 22;

    @Test
    void generatesIncreasingIdsWithinSameMillisecond() {
        FakeClock clock = new FakeClock(BASE, BASE, BASE);
        SnowflakeIdGenerator generator = new SnowflakeIdGenerator(3, 2, clock);

        long first = generator.nextId();
        long second = generator.nextId();
        long third = generator.nextId();

        assertTrue(second > first);
        assertTrue(third > second);
        assertEquals(BASE, timestampOf(first));
        assertEquals(0L, sequenceOf(first));
        assertEquals(1L, sequenceOf(second));
        assertEquals(2L, (first >> 17) & 31L);
        assertEquals(3L, (first >> 12) & 31L);
    }

    @Test
    void smallRollbackWaitsUntilClockCatchesUpAndContinuesSequence() {
        FakeClock clock = new FakeClock(BASE, BASE - 3, BASE - 3, BASE);
        SnowflakeIdGenerator generator = new SnowflakeIdGenerator(1, 1, clock);

        long first = generator.nextId();
        long second = generator.nextId();

        assertTrue(second > first);
        assertEquals(BASE, timestampOf(second));
        assertEquals(1L, sequenceOf(second));
    }

    @Test
    void largeRollbackIsRejected() {
        FakeClock clock = new FakeClock(BASE, BASE - 1000);
        SnowflakeIdGenerator generator = new SnowflakeIdGenerator(1, 1, clock);
        generator.nextId();

        IllegalStateException thrown = assertThrows(IllegalStateException.class, generator::nextId);
        assertTrue(thrown.getMessage().contains("1000"));
    }

    @Test
    void smallRollbackThatNeverCatchesUpTimesOut() {
        FakeClock clock = new FakeClock(BASE, BASE - 3);
        SnowflakeIdGenerator generator = new SnowflakeIdGenerator(1, 1, clock);
        generator.nextId();

        long started = System.nanoTime();
        IllegalStateException thrown = assertThrows(IllegalStateException.class, generator::nextId);
        assertTrue(thrown.getMessage().contains("Timed out"));
        assertTrue(System.nanoTime() - started < TimeUnit.SECONDS.toNanos(5));
    }

    @Test
    void sequenceOverflowWaitsForNextMillisecond() {
        FakeClock clock = new FakeClock();
        for (int i = 0; i <= 4096; i++) {
            clock.enqueue(BASE);
        }
        clock.enqueue(BASE + 1);
        SnowflakeIdGenerator generator = new SnowflakeIdGenerator(1, 1, clock);

        List<Long> ids = new ArrayList<>();
        for (int i = 0; i < 4097; i++) {
            ids.add(generator.nextId());
        }

        assertEquals(ids.size(), new HashSet<>(ids).size());
        for (int i = 1; i < ids.size(); i++) {
            assertTrue(ids.get(i) > ids.get(i - 1));
        }
        assertEquals(BASE + 1, timestampOf(ids.getLast()));
        assertEquals(0L, sequenceOf(ids.getLast()));
    }

    @Test
    void sequenceOverflowTimesOutWhenClockNeverAdvances() {
        FakeClock clock = new FakeClock(BASE);
        SnowflakeIdGenerator generator = new SnowflakeIdGenerator(1, 1, clock);
        for (int i = 0; i < 4096; i++) {
            generator.nextId();
        }

        long started = System.nanoTime();
        IllegalStateException thrown = assertThrows(IllegalStateException.class, generator::nextId);
        assertTrue(thrown.getMessage().contains("Timed out"));
        assertTrue(System.nanoTime() - started < TimeUnit.SECONDS.toNanos(5));
    }

    @Test
    void systemClockGeneratesPositiveIncreasingIds() {
        SnowflakeIdGenerator generator = new SnowflakeIdGenerator(1, 1);

        long first = generator.nextId();
        long second = generator.nextId();

        assertTrue(first > 0);
        assertTrue(second > first);
    }

    /** 从雪花 ID 提取毫秒时间戳。 */
    private static long timestampOf(long id) {
        return (id >> TIMESTAMP_SHIFT) + 1704067200000L;
    }

    /** 从雪花 ID 提取序列号。 */
    private static long sequenceOf(long id) {
        return id & 0xFFFL;
    }

    /**
     * 队列假时钟：按序返回预置毫秒值，队列耗尽后重复最后一次读数。
     * 同步取值保证并发读取顺序确定。
     */
    private static final class FakeClock implements LongSupplier {

        /** 待返回的毫秒值队列。 */
        private final Deque<Long> values = new ArrayDeque<>();

        /** 最后一次返回的毫秒值。 */
        private long last;

        /** 预置初始毫秒值序列。 */
        FakeClock(long... initial) {
            for (long value : initial) {
                enqueue(value);
            }
        }

        /** 追加一个待返回的毫秒值。 */
        synchronized void enqueue(long value) {
            values.addLast(value);
        }

        @Override
        public synchronized long getAsLong() {
            if (!values.isEmpty()) {
                last = values.pollFirst();
            }
            return last;
        }
    }
}
