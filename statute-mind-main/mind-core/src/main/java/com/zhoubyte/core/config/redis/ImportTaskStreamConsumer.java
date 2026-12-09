package com.zhoubyte.core.config.redis;

import com.alibaba.fastjson2.JSON;
import com.alibaba.fastjson2.JSONArray;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.zhoubyte.chunk.ChunkResult;
import com.zhoubyte.context.parseContext.DocumentParseStep;
import com.zhoubyte.core.model.entity.db.ImportTaskLogsEntity;
import com.zhoubyte.core.model.enums.ImportTaskLogEnum;
import com.zhoubyte.core.model.enums.ImportTaskStatus;
import com.zhoubyte.core.model.entity.db.ChunkEntity;
import com.zhoubyte.core.model.entity.db.ImportTaskEntity;
import com.zhoubyte.core.repository.db.ImportTaskLogsMapper;
import com.zhoubyte.core.service.ChunkService;
import com.zhoubyte.docling.ConvertDocumentRequest;
import com.zhoubyte.docling.ConvertDocumentResponse;
import com.zhoubyte.docling.DoclingRestClient;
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
import org.springframework.data.redis.core.StreamOperations;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.stream.StreamListener;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

import java.time.Duration;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;

@Component
@Slf4j
@RequiredArgsConstructor
public class ImportTaskStreamConsumer implements StreamListener<String, MapRecord<String, String, String>> {

    private final StringRedisTemplate redisTemplate;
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
    private final DoclingRestClient restClient;
    private final ImportTaskLogsMapper importTaskLogsMapper;

    @Value("${scorpio.chunk.cjk-size:2}")
    private Integer cjkSize;

    @Value("${scorpio.docling.converter-path:/v1/convert/source}")
    private String converterPath;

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
        // 获取文档解析上下文
        DocumentParseContext documentParseContext = scorpioContext.getDocumentParseContext();
        Map<String, Object> failed = new HashMap<>();
        for (UploadState uploadState : fileList) {
            // 解析分块
            CompletableFuture<Void> futureItem = CompletableFuture.runAsync(() -> {
                try {
                    UploadFileMetadata fileMetadata = fileStorageService.getUploadFileMetadata(uploadState.getKey());
                    // 上下文中的文件名以 initParseStep 注册的为准，后续步骤必须使用同一名称
                    String contextFilename = fileMetadata.getFilename();
                    // 1. 分块
                    ParsedDocument parsedDocument = executeParse(uploadState, contextFilename, taskId, documentParseContext);
                    if(parsedDocument == null) {
                        log.error("解析失败，解析对象为空");
                        return;
                    }
                    // 2. 分片
                    List<ChunkEntity> chunkEntityList = structureChunk(parsedDocument, documentParseContext, uploadState, taskId);
                    // 3. 分片向量化
                    documentParseContext.executeStep(taskId, contextFilename, "数据Embedding", embedStep -> {
                        long current = 1;
                        for (ChunkEntity chunkEntity : chunkEntityList) {
                            chunkEntity.setEmbedding(embeddingModel.embed(chunkEntity.getContent()));
                            embedStep.progress(current++, chunkEntityList.size());
                        }
                    }, false);
                    // 4. 数据持久化
                    documentParseContext.executeStep(taskId, contextFilename, "数据持久化", persistStep -> {
                        chunkService.saveOrUpdateBatch(chunkEntityList);
                    }, false);
                    List<String> chunkIdList = chunkEntityList.stream().map(ChunkEntity::getId).toList();
                    Map<String, String> body = Map.of(
                            RedisConstant.SYNC_TASK_MESSAGE_BODY_CHUNK_IDS,
                            objectMapper.writeValueAsString(chunkIdList));
                    // 消息体为 JSON 文本，走 String 序列化器写入，避免被 redisTemplate 的 JSON 序列化器再编码一层
                    redisTemplate.opsForStream().add(MapRecord.create(RedisConstant.SYNC_STREAM_KEY, body));
                } catch (Exception e) {
                    failed.put(uploadState.getFilename(), e.getMessage());
                    // 打印完整堆栈，便于定位真实抛出点
                    log.error("{}分块失败", uploadState.getKey(), e);
                }
                this.updateImportTaskLog(documentParseContext, uploadState.getFilename(), taskId);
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
        // 日志已全部落库，清理上下文释放内存
        documentParseContext.removeContext(taskId);
    }

    private ParsedDocument executeParse(UploadState uploadState, String filename, String taskId, DocumentParseContext documentParseContext) {
        return documentParseContext.executeStep(taskId, filename, "解析文档-内容分块", step -> {
            byte[] fileData = fileStorageService.getFileContent(uploadState.getKey());
            // 上下文中的文件名以 initParseStep 注册的为准，后续步骤必须使用同一名称
            ConvertDocumentRequest convertRequest = ConvertDocumentRequest.builder()
                    .sources(List.of(ConvertDocumentRequest.Sources.builder()
                            .filename(uploadState.getFilename())
                            .base64String(Base64.getEncoder().encodeToString(fileData))
                            .kind("file").build()
                    )).build();
            try{
                ConvertDocumentResponse response = restClient.doPostRequest(converterPath,null, convertRequest);
                if(response == null) {
                    return null;
                }
                step.setExecuteProgress(50f);
                Object jsonContent = response.getDocument().getJsonContent();
                // jsonContent 是嵌套对象而非字符串，需序列化为合法 JSON 再交给解析器
                String documentJson = jsonContent instanceof String json ? json : objectMapper.writeValueAsString(jsonContent);
                return parserRouter.parse(documentJson, filename, taskId, documentParseContext);
            }catch (Exception e) {
                throw new RuntimeException(e);
            }
        }, false);
    }

    private List<ChunkEntity> structureChunk(ParsedDocument document, DocumentParseContext context, UploadState uploadState, String taskId) {
        String filename = uploadState.getFilename();
        // 分片预处理
        return context.executeStep(taskId, filename, "chunk预处理-转换", preStep -> {
            List<ChunkResult> chunk = structureAwareChunk.chunk(document, taskId, context);
            List<ChunkEntity> entities = new ArrayList<>(chunk.size());
            long current = 1;
            for (ChunkResult chunkResult : chunk) {
                String preTokenizer = SimpleTokenizer.preHandleTokenizer(chunkResult.getContent(), cjkSize);
                entities.add(ChunkEntity.builder()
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
                        .build());
                preStep.progress(current++, chunk.size());
            }
            return entities;
        }, false);
    }


    private void updateImportTaskStatus(ImportTaskEntity taskEntity, ImportTaskStatus taskStatus) {
        if(taskStatus == taskEntity.getTaskStatus()) {
            return;
        }
        taskEntity.updateTaskStatus(taskStatus);
        importTaskMapper.updateById(taskEntity);
    }

    private synchronized void updateImportTaskLog(DocumentParseContext context, String filename, String taskId) {
        List<ImportTaskLogsEntity> taskLogs = importTaskLogsMapper.selectList(Wrappers.lambdaQuery(ImportTaskLogsEntity.class).eq(ImportTaskLogsEntity::getTaskId, taskId));
        ImportTaskLogsEntity entity = taskLogs.stream()
                .filter(item -> item.getFilename().equals(filename))
                .findFirst()
                .orElseGet(() -> {
                    ImportTaskLogsEntity importTaskLogsEntity = new ImportTaskLogsEntity();
                    importTaskLogsEntity.setFilename(filename);
                    importTaskLogsEntity.setTaskId(taskId);
                    importTaskLogsEntity.setLogType(ImportTaskLogEnum.IMPORT_TASK.name());
                    return importTaskLogsEntity;
                });
        String jsonString = JSONArray.toJSONString(context.findParseStep(taskId, filename));
        entity.setContent(jsonString);
        importTaskLogsMapper.insertOrUpdate(entity);
    }
}
