package com.zhoubyte.core.config.redis;

import com.zhoubyte.chunk.ChunkResult;
import com.zhoubyte.core.model.dto.ImportTaskStatus;
import com.zhoubyte.core.model.entity.db.ChunkEntity;
import com.zhoubyte.core.model.entity.db.ImportTaskEntity;
import com.zhoubyte.core.service.ChunkService;
import io.micrometer.common.util.StringUtils;
import tools.jackson.core.type.TypeReference;
import com.zhoubyte.block.ParsedDocument;
import com.zhoubyte.chunk.StructureAwareChunk;
import com.zhoubyte.config.ImportProperties;
import com.zhoubyte.context.ScorpioContext;
import com.zhoubyte.context.parseContext.DocumentParseContext;
import com.zhoubyte.core.common.RedisConstant;
import com.zhoubyte.core.repository.db.ImportTaskMapper;
import com.zhoubyte.parser.ParserRouter;
import com.zhoubyte.s3.FileStorageService;
import com.zhoubyte.s3.UploadFileMetadata;
import com.zhoubyte.s3.UploadState;
import com.zhoubyte.utils.SimpleTokenizer;
import com.zhoubyte.utils.SparseEncoder;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.connection.stream.MapRecord;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.StreamOperations;
import org.springframework.data.redis.stream.StreamListener;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.time.Duration;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;

@Component
@Slf4j
@RequiredArgsConstructor
public class ImportTaskStreamConsumer implements StreamListener<String, MapRecord<String, String, String>> {

    private final RedisTemplate<String, Object> redisTemplate;
    private final ImportProperties importProperties;
    private final FileStorageService fileStorageService;
    private final ScorpioContext scorpioContext;
    private final ParserRouter parserRouter;
    private final Executor fileImportExecutor;
    private final StructureAwareChunk structureAwareChunk;
    private final SparseEncoder sparseEncoder;
    private final EmbeddingModel embeddingModel;
    private final ObjectMapper objectMapper;
    private final ImportTaskMapper importTaskMapper;
    private final ChunkService chunkService;

    @Value("${scorpio.chunk.cjk-size:2}")
    private Integer cjkSize;

    @Override
    public void onMessage(MapRecord<String, String, String> message) {
        StreamOperations<String, Object, Object> streamOperations = redisTemplate.opsForStream();
        Map<String, String> messageBody = message.getValue();
        String ip = messageBody.get(RedisConstant.IMPORT_TASK_MESSAGE_BODY_CLIENT_IP);
        if(StringUtils.isEmpty(ip)) {
            throw new RuntimeException("导入任务的ClientIP为空");
        }
        Object uploadedFileList = messageBody.get(RedisConstant.IMPORT_TASK_MESSAGE_BODY_FILE_LIST);
        List<UploadState> fileList = objectMapper.readValue(uploadedFileList.toString(), new TypeReference<>() {});
        if(fileList == null || fileList.isEmpty()) {
            log.info("已导入文件列表为空");
            return;
        }
        if(!messageBody.containsKey(RedisConstant.IMPORT_TASK_MESSAGE_BODY_TASK_ID)) {
            throw new RuntimeException("非法导入任务");
        }
        String taskId = messageBody.get(RedisConstant.IMPORT_TASK_MESSAGE_BODY_TASK_ID);
        // 判断当前用户是否存在导入任务
        String importLock = RedisConstant.PARSE_LOCK + ip;
        if(redisTemplate.hasKey(importLock)) {
            throw new RuntimeException("当前用户有正在执行的导入文件");
        }
        if(fileList.size() > importProperties.getImportFileSize()) {
            throw new IllegalArgumentException("单次导入最多支持"+importProperties.getImportFileSize()+"个文件");
        }
        ImportTaskEntity taskEntity = importTaskMapper.selectById(taskId);
        if(taskEntity == null) {
            throw new RuntimeException("当前导入任务未创建");
        }
        this.updateImportTaskStatus(taskEntity, ImportTaskStatus.INVOKE);
        // 加锁
        redisTemplate.opsForValue().set(importLock, "1", Duration.ofMinutes(importProperties.getTaskLockTime()));
        List<CompletableFuture<Void>> futureList = new ArrayList<>();
        DocumentParseContext documentParseContext = scorpioContext.getDocumentParseContext();
        Map<String, Object> failed = new HashMap<>();
        for (UploadState uploadState : fileList) {
            // 解析分块
            CompletableFuture<Void> futureItem = CompletableFuture.runAsync(() -> {
                try {
                    UploadFileMetadata fileMetadata = fileStorageService.getUploadFileMetadata(uploadState.getKey());
                    byte[] fileData = fileStorageService.getFileContent(uploadState.getKey());
                    ParsedDocument parse = parserRouter.parse(fileData, fileMetadata.getFilename(), documentParseContext);
                    if(parse != null) {
                        // 分片向量化 -> 入库
                        List<ChunkResult> chunk = structureAwareChunk.chunk(parse);
                        List<ChunkEntity> chunkEntityList = chunk.stream().map(chunkResult -> {
                            // 预处理
                            String preTokenizer = SimpleTokenizer.preHandleTokenizer(chunkResult.getContent(), cjkSize);
                            ChunkEntity chunkEntity = ChunkEntity.builder()
                                    .title(chunkResult.getTitle())
                                    .sourceFile(uploadState.getFilename())
                                    .targetFile(uploadState.getAbsolutePath())
                                    .content(chunkResult.getContent())
                                    .contentTok(preTokenizer)
                                    .sparse(sparseEncoder.encodeIndex(preTokenizer))
                                    .sectionPath(chunkResult.getSectionPath())
                                    .blockType(chunkResult.getBlockType())
                                    .taskId(taskId)
                                    .bindPicture(chunkResult.getBindPictures())
                                    .build();
                            float[] chunkEmbed = embeddingModel.embed(chunkResult.getContent());
                            chunkEntity.setEmbedding(chunkEmbed);
                            return chunkEntity;
                        }).toList();
                        chunkService.saveOrUpdateBatch(chunkEntityList);
                        // 提交同步消息
                        List<String> chunkIdList = chunkEntityList.stream().map(ChunkEntity::getId).toList();
                        Map<String, String> body = Map.of(
                                RedisConstant.SYNC_TASK_MESSAGE_BODY_CHUNK_IDS,
                                objectMapper.writeValueAsString(chunkIdList));
                        streamOperations.add(MapRecord.create(RedisConstant.SYNC_STREAM_KEY, body));
                    }else {
                        log.error("解析失败，解析对象为空");
                    }
                } catch (IOException e) {
                    failed.put(uploadState.getFilename(), e.getMessage());
                    log.error("{}分块失败，{}", uploadState.getKey(), e.getMessage());
                }
            }, fileImportExecutor);
            futureList.add(futureItem);
        }
        // 等待全部完成
        CompletableFuture.allOf(futureList.toArray(new CompletableFuture[0])).join();
        // 释放一系列资源
        redisTemplate.delete(importLock);
        streamOperations.acknowledge(RedisConstant.IMPORT_STREAM_CONSUMER_GROUP_NAME, message);
        taskEntity.setMsg(objectMapper.writeValueAsString(failed));
        taskEntity.setFailedCount(failed.size());
        this.updateImportTaskStatus(taskEntity, ImportTaskStatus.END);
    }


    private void updateImportTaskStatus(ImportTaskEntity taskEntity, ImportTaskStatus taskStatus) {
        if(taskStatus == taskEntity.getTaskStatus()) {
            return;
        }
        taskEntity.updateTaskStatus(taskStatus);
        importTaskMapper.updateById(taskEntity);
    }
}
