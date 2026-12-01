package com.zhoubyte.core.config.redis;

import com.zhoubyte.core.common.RedisConstant;
import com.zhoubyte.core.model.entity.db.ChunkEntity;
import com.zhoubyte.core.model.entity.es.ChunkIndex;
import com.zhoubyte.core.repository.es.ChunkEsDao;
import com.zhoubyte.core.service.ChunkService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.connection.stream.MapRecord;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.stream.StreamListener;
import org.springframework.stereotype.Component;
import org.springframework.util.CollectionUtils;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

import java.util.List;
import java.util.Map;

/**
 * 分片同步任务消费者：DB(chunk) -> ES(chunk_index)
 */
@Component
@Slf4j
@RequiredArgsConstructor
public class ChunkSyncTaskStreamConsumer implements StreamListener<String, MapRecord<String, String, String>> {

    private final RedisTemplate<String, Object> redisTemplate;
    private final ChunkEsDao chunkEsDao;
    private final ObjectMapper objectMapper;
    private final ChunkService chunkService;

    @Override
    public void onMessage(MapRecord<String, String, String> message) {
        Map<String, String> messageBody = message.getValue();
        if(messageBody.isEmpty()) {
            throw new RuntimeException("消息体为空");
        }
        if(!messageBody.containsKey(RedisConstant.SYNC_TASK_MESSAGE_BODY_CHUNK_IDS)) {
            log.info("messageBody={}", messageBody);
            throw new RuntimeException("消息内容不合法");
        }
        String bodyJson = messageBody.get(RedisConstant.SYNC_TASK_MESSAGE_BODY_CHUNK_IDS);
        List<String> chunkIds = objectMapper.readValue(bodyJson, new TypeReference<>() {});
        if(CollectionUtils.isEmpty(chunkIds)) {
            log.info("分片同步消息中的chunkIds为空，跳过");
            this.acknowledge(message);
            return;
        }
        List<ChunkEntity> chunkEntities = chunkService.listByIds(chunkIds);
        if(CollectionUtils.isEmpty(chunkEntities)) {
            log.warn("根据chunkIds未查询到分片，chunkIds={}", chunkIds);
            this.acknowledge(message);
            return;
        }
        if(chunkEntities.size() < chunkIds.size()) {
            log.warn("部分分片在DB中不存在，期望{}条，实际{}条，chunkIds={}",
                    chunkIds.size(), chunkEntities.size(), chunkIds);
        }
        // DB实体 -> ES索引文档
        List<ChunkIndex> chunkIndexList = chunkEntities.stream()
                .map(this::toChunkIndex)
                .toList();
        chunkEsDao.saveAll(chunkIndexList);
        log.info("分片同步ES完成，数量={}", chunkIndexList.size());
        this.acknowledge(message);
    }

    private ChunkIndex toChunkIndex(ChunkEntity entity) {
        return ChunkIndex.builder()
                .chunkId(entity.getId())
                .title(entity.getTitle())
                .sourceFile(entity.getSourceFile())
                .targetFile(entity.getTargetFile())
                .content(entity.getContent())
                .contentTok(entity.getContentTok())
                .sparse(entity.getSparse())
                .embedding(entity.getEmbedding())
                .blockType(entity.getBlockType())
                .sectionPath(entity.getSectionPath())
                .page(entity.getPage())
                .build();
    }

    private void acknowledge(MapRecord<String, String, String> message) {
        redisTemplate.opsForStream().acknowledge(
                RedisConstant.SYNC_STREAM_CONSUMER_GROUP_NAME, message);
    }
}
