package com.zhoubyte.core.config.redis;

import com.zhoubyte.core.common.RedisConstant;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.NestedExceptionUtils;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.connection.stream.Consumer;
import org.springframework.data.redis.connection.stream.MapRecord;
import org.springframework.data.redis.connection.stream.ReadOffset;
import org.springframework.data.redis.connection.stream.StreamOffset;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.serializer.GenericJacksonJsonRedisSerializer;
import org.springframework.data.redis.serializer.StringRedisSerializer;
import org.springframework.data.redis.stream.StreamMessageListenerContainer;

import java.time.Duration;
import java.util.Map;

@Configuration
@Slf4j
public class RedisConfig {

    @Bean
    public RedisTemplate<String, Object> redisTemplate(RedisConnectionFactory connectionFactory) {
        RedisTemplate<String, Object> template = new RedisTemplate<>();
        template.setConnectionFactory(connectionFactory);

        // key 与 hash key 用字符串序列化，保证 redis-cli 中可读
        StringRedisSerializer keySerializer = new StringRedisSerializer();
        // value 用 JSON 序列化（含 @class 类型信息，对象可原样反序列化）
        GenericJacksonJsonRedisSerializer valueSerializer = GenericJacksonJsonRedisSerializer.builder().build();

        template.setKeySerializer(keySerializer);
        template.setHashKeySerializer(keySerializer);
        template.setValueSerializer(valueSerializer);
        template.setHashValueSerializer(valueSerializer);

        template.afterPropertiesSet();
        return template;
    }

    @Bean("importTaskMessageListenerContainer")
    public StreamMessageListenerContainer<String, MapRecord<String, String, String>> importTaskMessageListenerContainer(
            RedisTemplate<String, Object> redisTemplate,
            RedisConnectionFactory factory, ImportTaskStreamConsumer importTaskStreamConsumer) {

        StreamMessageListenerContainer<String, MapRecord<String, String, String>> container = this.initContainer(factory);
        // 初始化队列
        if(!redisTemplate.hasKey(RedisConstant.IMPORT_STREAM_KEY)) {
            redisTemplate.opsForStream().add(RedisConstant.IMPORT_STREAM_KEY, Map.of(RedisConstant.STREAM_INIT_KEY, RedisConstant.STREAM_INIT_BODY));
        }
        // 初始化消费者组
        if(redisTemplate.opsForStream().groups(RedisConstant.IMPORT_STREAM_KEY).isEmpty()) {
            redisTemplate.opsForStream().createGroup(RedisConstant.IMPORT_STREAM_KEY, RedisConstant.IMPORT_STREAM_CONSUMER_GROUP_NAME);
        }
        container.receive(
                Consumer.from(RedisConstant.IMPORT_STREAM_CONSUMER_GROUP_NAME, RedisConstant.IMPORT_STREAM_CONSUMER_NAMER),
                StreamOffset.create(RedisConstant.IMPORT_STREAM_KEY, ReadOffset.lastConsumed()),
                importTaskStreamConsumer
        );
        container.start();
        return container;
    }

    @Bean("syncTaskMessageListenerContainer")
    public StreamMessageListenerContainer<String, MapRecord<String, String, String>> syncTaskMessageListenerContainer(
            RedisTemplate<String, Object> redisTemplate,
            RedisConnectionFactory factory, ChunkSyncTaskStreamConsumer chunkSyncTaskStreamConsumer) {

        StreamMessageListenerContainer<String, MapRecord<String, String, String>> container = this.initContainer(factory);
        // 初始化队列
        if(!redisTemplate.hasKey(RedisConstant.SYNC_STREAM_KEY)) {
            redisTemplate.opsForStream().add(RedisConstant.SYNC_STREAM_KEY, Map.of(RedisConstant.STREAM_INIT_KEY, RedisConstant.STREAM_INIT_BODY));
        }
        // 初始化消费者组
        if(redisTemplate.opsForStream().groups(RedisConstant.SYNC_STREAM_KEY).isEmpty()) {
            redisTemplate.opsForStream().createGroup(RedisConstant.SYNC_STREAM_KEY, RedisConstant.SYNC_STREAM_CONSUMER_GROUP_NAME);
        }
        container.receive(
                Consumer.from(RedisConstant.SYNC_STREAM_CONSUMER_GROUP_NAME, RedisConstant.SYNC_STREAM_CONSUMER_NAME),
                StreamOffset.create(RedisConstant.SYNC_STREAM_KEY, ReadOffset.lastConsumed()),
                chunkSyncTaskStreamConsumer
        );
        container.start();
        return container;
    }


    private StreamMessageListenerContainer<String, MapRecord<String, String, String>>  initContainer(RedisConnectionFactory factory) {
        StreamMessageListenerContainer.StreamMessageListenerContainerOptions<String, MapRecord<String, String, String>> containerOptions
                = StreamMessageListenerContainer.StreamMessageListenerContainerOptions.builder()
                .pollTimeout(Duration.ofSeconds(5))
                .batchSize(1)
                .serializer(new StringRedisSerializer())
                .errorHandler(this::handlePollError)
                .build();
       return StreamMessageListenerContainer.create(factory, containerOptions);
    }

    /* 应用关闭时 Lettuce 连接工厂先销毁，轮询线程挂起的阻塞读会以「连接关闭」异常收尾，
     * 属正常退出；仅对这类异常降级为 INFO，其余仍按 ERROR 打印完整堆栈。 */
    private void handlePollError(Throwable t) {
        Throwable root = NestedExceptionUtils.getMostSpecificCause(t);
        String msg = String.valueOf(root.getMessage()).toLowerCase();
        if(msg.contains("closed") || msg.contains("interrupt") || msg.contains("shut down") || msg.contains("shutdown")) {
            log.info("Redis Stream 监听随应用关闭退出：{}", root.getMessage());
            return;
        }
        log.error("Redis Stream 监听异常", t);
    }

}
