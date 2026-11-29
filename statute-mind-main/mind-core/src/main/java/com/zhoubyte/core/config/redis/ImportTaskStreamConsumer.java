package com.zhoubyte.core.config.redis;

import tools.jackson.core.type.TypeReference;
import com.zhoubyte.block.ParsedDocument;
import com.zhoubyte.chunk.StructureAwareChunk;
import com.zhoubyte.config.ImportProperties;
import com.zhoubyte.context.ScorpioContext;
import com.zhoubyte.context.parseContext.DocumentParseContext;
import com.zhoubyte.core.common.RedisConstant;
import com.zhoubyte.core.model.entity.ChunkEntity;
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
public class ImportTaskStreamConsumer implements StreamListener<String, MapRecord<String, String, Object>> {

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

    @Value("${scorpio.chunk.cjk-size:2}")
    private Integer cjkSize;

    @Override
    public void onMessage(MapRecord<String, String, Object> message) {
        StreamOperations<String, Object, Object> streamOperations = redisTemplate.opsForStream();
        Map<String, Object> messageBody = message.getValue();
        String ip = messageBody.get("clientIp").toString();
        List<UploadState> fileList = objectMapper.readValue(messageBody.get("uploadedFileList").toString(), new TypeReference<List<UploadState>>() {});
        // 判断当前用户是否存在导入任务
        String importLock = RedisConstant.PARSE_LOCK + ip;
        if(redisTemplate.hasKey(importLock)) {
            throw new RuntimeException("当前用户有正在执行的导入文件");
        }
        if(fileList.size() > importProperties.getImportFileSize()) {
            throw new IllegalArgumentException("单次导入最多支持"+importProperties.getImportFileSize()+"个文件");
        }
        redisTemplate.opsForValue().set(importLock, "1", Duration.ofMinutes(importProperties.getTaskLockTime()));
        List<CompletableFuture<ParsedDocument>> futureList = new ArrayList<>();
        DocumentParseContext documentParseContext = scorpioContext.getDocumentParseContext();
        for (UploadState uploadState : fileList) {
            CompletableFuture<ParsedDocument> futureItem = CompletableFuture.supplyAsync(() -> {
                try {
                    UploadFileMetadata fileMetadata = fileStorageService.getUploadFileMetadata(uploadState.getKey());
                    byte[] fileData = fileStorageService.getFileContent(uploadState.getKey());
                    return parserRouter.parse(fileData, fileMetadata.getFilename(), documentParseContext);
                } catch (IOException e) {
                    log.error("{}分块失败，{}", uploadState.getKey(), e.getMessage());
                    return null;
                }
            }, fileImportExecutor);
            futureList.add(futureItem);
        }
        // 等待全部完成 + 收集分块结果
        CompletableFuture.allOf(futureList.toArray(new CompletableFuture[0])).join();
        List<ParsedDocument> resultList = futureList.stream().map(CompletableFuture::join).toList();
        // 分片向量化 -> 入库
        List<ChunkEntity> list = resultList.stream().filter(Objects::nonNull).map(structureAwareChunk::chunk)
                .flatMap(List::stream)
                .map(chunkResult -> {
                    String chunkId = "chunk-" + UUID.randomUUID();
                    // 预处理
                    String preTokenizer = SimpleTokenizer.preHandleTokenizer(chunkResult.getContent(), cjkSize);
                    ChunkEntity chunkEntity = ChunkEntity.builder()
                            .chunkId(chunkId)
                            .title(chunkResult.getTitle())
                            .sourceFile(chunkResult.getSourceFilename())
                            .targetFile(null)
                            .content(chunkResult.getContent())
                            .contentTok(preTokenizer)
                            .sparse(sparseEncoder.encodeIndex(preTokenizer))
                            .embedding(null)
                            .sectionPath(chunkResult.getSectionPath())
                            .blockType(chunkResult.getBlockType())
                            .page(chunkResult.getPage())
                            .build();
                    float[] chunkEmbed = embeddingModel.embed(chunkResult.getContent());
                    chunkEntity.setEmbedding(chunkEmbed);
                    return chunkEntity;
                }).toList();
        // todo 批量入库

        redisTemplate.delete(importLock);
        streamOperations.acknowledge(RedisConstant.IMPORT_STREAM_GROUP_NAME, message);
    }
}
