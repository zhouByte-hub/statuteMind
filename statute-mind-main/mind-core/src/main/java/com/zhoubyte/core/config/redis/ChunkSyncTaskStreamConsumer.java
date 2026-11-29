package com.zhoubyte.core.config.redis;

import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.connection.stream.MapRecord;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.stream.StreamListener;
import org.springframework.stereotype.Component;

@Component
@Slf4j
public class ChunkSyncTaskStreamConsumer implements StreamListener<String, MapRecord<String, String, Object>> {

    private final RedisTemplate<String, Object> redisTemplate;

    public ChunkSyncTaskStreamConsumer(RedisTemplate<String, Object> redisTemplate) {
        this.redisTemplate = redisTemplate;
    }


    @Override
    public void onMessage(MapRecord<String, String, Object> message) {

    }
}
