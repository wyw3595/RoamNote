package com.convershop.ai.utils;

import lombok.RequiredArgsConstructor;
import org.redisson.api.RBloomFilter;
import org.redisson.api.RedissonClient;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class BloomFilterUtil {

    private final RedissonClient redissonClient;

    public <T> RBloomFilter<T> getBloomFilter(String name, long expectedInsertions, double falseProbability) {
        RBloomFilter<T> bloomFilter = redissonClient.getBloomFilter(name);
        bloomFilter.tryInit(expectedInsertions, falseProbability);
        return bloomFilter;
    }

    public <T> boolean add(RBloomFilter<T> bloomFilter, T value) {
        return bloomFilter.add(value);
    }

    public <T> boolean contains(RBloomFilter<T> bloomFilter, T value) {
        return bloomFilter.contains(value);
    }

    public long count(RBloomFilter<?> bloomFilter) {
        return bloomFilter.count();
    }
}
