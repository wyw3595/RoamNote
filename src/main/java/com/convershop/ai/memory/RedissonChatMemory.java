package com.convershop.ai.memory;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import dev.langchain4j.data.message.ChatMessage;
import dev.langchain4j.store.memory.chat.ChatMemoryStore;
import org.redisson.api.RMapCache;
import org.redisson.api.RedissonClient;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;

@Component
public class RedissonChatMemory implements ChatMemoryStore {

    private static final String MAP_KEY = "chat:memory";
    private static final int MAX_MESSAGES = 20;
    private static final int TTL_MINUTES = 30;

    @Autowired
    private RedissonClient redissonClient;

    private final ObjectMapper mapper = new ObjectMapper();

    private RMapCache<String, String> getMapCache() {
        return redissonClient.getMapCache(MAP_KEY);
    }

    @Override
    public List<ChatMessage> getMessages(Object memoryId) {
        String json = getMapCache().get(memoryId.toString());
        if (json == null) {
            return new ArrayList<>();
        }
        try {
            return mapper.readValue(json, new TypeReference<List<ChatMessage>>() {});
        } catch (Exception e) {
            return new ArrayList<>();
        }
    }

    @Override
    public void updateMessages(Object memoryId, List<ChatMessage> messages) {
        List<ChatMessage> trimmed = messages;
        if (messages.size() > MAX_MESSAGES) {
            trimmed = new ArrayList<>(messages.subList(messages.size() - MAX_MESSAGES, messages.size()));
        }
        try {
            String json = mapper.writeValueAsString(trimmed);
            getMapCache().put(memoryId.toString(), json, TTL_MINUTES, TimeUnit.MINUTES);
        } catch (Exception e) {
            // silently fail, memory is best-effort
        }
    }

    @Override
    public void deleteMessages(Object memoryId) {
        getMapCache().remove(memoryId.toString());
    }
}
