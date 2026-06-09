package com.convershop.ai.component;

import com.convershop.ai.entity.Note;
import com.convershop.ai.entity.Shop;
import com.convershop.ai.mapper.NoteMapper;
import com.convershop.ai.service.IShopService;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.redisson.api.RBloomFilter;
import org.redisson.api.RedissonClient;
import org.springframework.stereotype.Component;

import java.util.List;

@Slf4j
@Component
@RequiredArgsConstructor
public class BloomFilterInitializer {

    private final RedissonClient redissonClient;
    private final IShopService shopService;
    private final NoteMapper noteMapper;

    public static final String SHOP_BLOOM_KEY = "bloom:shop:id";
    public static final String NOTE_BLOOM_KEY = "bloom:note:id";

    @PostConstruct
    public void init() {
        initShopBloom();
        initNoteBloom();
    }

    private void initShopBloom() {
        RBloomFilter<String> bloomFilter = redissonClient.getBloomFilter(SHOP_BLOOM_KEY);
        boolean initialized = bloomFilter.tryInit(100_000L, 0.01);
        if (!initialized) {
            log.info("店铺布隆过滤器已存在，跳过初始化 (当前元素数: {})", bloomFilter.count());
            return;
        }
        List<Shop> shops = shopService.list();
        for (Shop shop : shops) {
            bloomFilter.add(shop.getId().toString());
        }
        log.info("店铺布隆过滤器初始化完成，加载 {} 条 ID", shops.size());
    }

    private void initNoteBloom() {
        RBloomFilter<String> bloomFilter = redissonClient.getBloomFilter(NOTE_BLOOM_KEY);
        boolean initialized = bloomFilter.tryInit(1_000_000L, 0.01);
        if (!initialized) {
            log.info("笔记布隆过滤器已存在 (当前元素数: {})", bloomFilter.count());
            return;
        }
        List<Note> notes = noteMapper.selectList(
                new LambdaQueryWrapper<Note>().select(Note::getId));
        for (Note note : notes) {
            bloomFilter.add(note.getId().toString());
        }
        log.info("笔记布隆过滤器初始化完成，加载 {} 条 ID", notes.size());
    }
}
