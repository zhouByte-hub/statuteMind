package com.zhoubyte.core.service.impl;

import com.alibaba.fastjson2.JSON;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import com.zhoubyte.config.ImportProperties;
import com.zhoubyte.context.ScorpioContext;
import com.zhoubyte.context.parseContext.DocumentParseStep;
import com.zhoubyte.core.model.entity.db.ChunkEntity;
import com.zhoubyte.core.model.entity.db.ImportTaskEntity;
import com.zhoubyte.core.model.entity.db.ImportTaskLogsEntity;
import com.zhoubyte.core.model.enums.ImportTaskStatus;
import com.zhoubyte.core.model.request.ImportTaskQuery;
import com.zhoubyte.core.repository.db.ChunkMapper;
import com.zhoubyte.core.repository.db.ImportTaskLogsMapper;
import com.zhoubyte.core.repository.db.ImportTaskMapper;
import com.zhoubyte.core.service.ImportTaskService;
import io.micrometer.common.util.StringUtils;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;

@Service
@Slf4j
@RequiredArgsConstructor
public class ImportTaskServiceImpl extends ServiceImpl<ImportTaskMapper, ImportTaskEntity> implements ImportTaskService {

    private final ImportTaskMapper importTaskMapper;
    private final ChunkMapper chunkMapper;
    private final ImportTaskLogsMapper importTaskLogsMapper;
    private final ScorpioContext scorpioContext;
    private final ScheduledExecutorService importLogSseScheduler;
    private final ImportProperties importProperties;

    @Override
    public Page<ImportTaskEntity> importTaskList(ImportTaskQuery taskQuery) {
        int page = Math.max(0, taskQuery.getPage()), size = Math.max(10, taskQuery.getSize());
        LambdaQueryWrapper<ImportTaskEntity> taskWrapper = Wrappers.<ImportTaskEntity>lambdaQuery()
                .eq(StringUtils.isNotEmpty(taskQuery.getStatus()), ImportTaskEntity::getTaskStatus, taskQuery.getStatus())
                .like(StringUtils.isNotEmpty(taskQuery.getQuery()), ImportTaskEntity::getUploadFilesJson, taskQuery.getQuery());
        Page<ImportTaskEntity> result = importTaskMapper.selectPage(new Page<>(page, size), taskWrapper);
        List<String> taskIdList = result.getRecords().stream().map(ImportTaskEntity::getTaskId).toList();
        LambdaQueryWrapper<ChunkEntity> chunkWrapper = Wrappers.lambdaQuery(ChunkEntity.class)
                .select(ChunkEntity::getSourceFile, ChunkEntity::getTargetFile)
                .in(ChunkEntity::getTaskId, taskIdList);
        Map<String, List<ChunkEntity>> collect = chunkMapper.selectList(chunkWrapper)
                .stream().collect(Collectors.groupingBy(ChunkEntity::getTaskId));
        for (ImportTaskEntity record : result.getRecords()) {
            List<ChunkEntity> chunkEntities = collect.get(record.getTaskId());
            if(chunkEntities == null || chunkEntities.isEmpty()) {
                continue;
            }
            List<Map<String, String>> list = chunkEntities.stream()
                    .map(chunk -> Map.of("filename", chunk.getSourceFile(), "path", chunk.getTargetFile()))
                    .toList();
            record.setFileList(list);
        }
        return result;
    }

    @Override
    public SseEmitter streamImportLogs(String taskId) {
        if(StringUtils.isEmpty(taskId)) {
            throw new IllegalArgumentException("任务ID不能为空");
        }
        SseEmitter emitter = new SseEmitter(importProperties.getSseLog().getTimeout());
        ScheduledFuture<?> future = importLogSseScheduler.scheduleWithFixedDelay(() -> {
            try {
                ImportTaskEntity taskEntity = importTaskMapper.selectById(taskId);
                if(taskEntity == null) {
                    emitter.complete();
                    return;
                }
                Map<String, Object> payload = new LinkedHashMap<>();
                payload.put("taskId", taskId);
                payload.put("taskStatus", taskEntity.getTaskStatus().name());
                payload.put("files", aggregateImportLogs(taskId));
                emitter.send(SseEmitter.event().name("log").data(JSON.toJSONString(payload), MediaType.APPLICATION_JSON));
                // 任务终态后关闭连接
                if(taskEntity.getTaskStatus() == ImportTaskStatus.END || taskEntity.getTaskStatus() == ImportTaskStatus.ERROR) {
                    emitter.complete();
                }
            } catch (Exception e) {
                log.warn("导入日志推送中断, taskId={}", taskId, e);
                emitter.completeWithError(e);
                // 抛出异常让调度器停止后续轮询，避免连接已断开仍持续推送
                throw new IllegalStateException("导入日志推送中断", e);
            }
        }, 0, importProperties.getSseLog().getPushInterval(), TimeUnit.MILLISECONDS);
        emitter.onCompletion(() -> future.cancel(false));
        emitter.onTimeout(emitter::complete);
        emitter.onError(error -> future.cancel(false));
        return emitter;
    }

    // 从上下文和数据库中聚合导入日志信息
    private Map<String, List<DocumentParseStep>> aggregateImportLogs(String taskId) {
        Map<String, List<DocumentParseStep>> merged = new LinkedHashMap<>();
        List<ImportTaskLogsEntity> logs = importTaskLogsMapper
                .selectList(Wrappers.lambdaQuery(ImportTaskLogsEntity.class).eq(ImportTaskLogsEntity::getTaskId, taskId));

        for (ImportTaskLogsEntity log : logs) {
            if(StringUtils.isEmpty(log.getContent())) {
                merged.put(log.getFilename(), List.of()); continue;
            }
            merged.put(log.getFilename(), JSON.parseArray(log.getContent(), DocumentParseStep.class));
        }
        Map<String, List<DocumentParseStep>> contextLog = scorpioContext.getDocumentParseContext().findTaskParseStep(taskId);
        if(!contextLog.isEmpty()) {
            merged.putAll(contextLog);
        }
        return merged;
    }

}
