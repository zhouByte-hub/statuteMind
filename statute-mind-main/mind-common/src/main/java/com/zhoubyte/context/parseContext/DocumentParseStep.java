package com.zhoubyte.context.parseContext;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;

@Data
public class DocumentParseStep {

    private String stepId;                                      // 步骤编号-自动生成
    private String stepName;                                    // 步骤名称
    private String description;                                 // 步骤基本描述
    private LocalDateTime createTime;                           // 步骤创建时间
    // 以下字段由执行线程写入、SSE 推送线程读取，需保证跨线程可见性
    private volatile LocalDateTime completeTime;                // 步骤完成时间
    private volatile Integer order;                             // 步骤顺序
    private volatile List<DocumentParseStep> subStep;           // 子步骤
    private volatile Float executeProgress;                     // 执行进度
    private volatile StepExecuteResultEnum result;              // 执行结果
    private volatile String errorMsg;                           // 当前步骤的错误信息


    /**
     * 供日志反序列化使用（import_task_logs.content 还原步骤树）
     */
    public DocumentParseStep() {
        this.order = 0;
        this.subStep = new CopyOnWriteArrayList<>();
        this.executeProgress = 0.0f;
        this.result = StepExecuteResultEnum.UNEXECUTE;
    }


    public DocumentParseStep(String stepName) {
        this();
        this.stepId = UUID.randomUUID().toString();
        this.stepName = stepName;
        this.createTime = LocalDateTime.now();
    }


    public void start() {
        this.result = StepExecuteResultEnum.EXECUTE;
    }

    public void complete() {
        this.completeTime = LocalDateTime.now();
        this.executeProgress = 100.0f;
        this.result = StepExecuteResultEnum.SUCCESS;
    }

    public void fail(String errorMsg) {
        this.completeTime = LocalDateTime.now();
        this.result = StepExecuteResultEnum.FAILED;
        this.errorMsg = errorMsg;
    }

    public void progress(long current, long total) {
        this.executeProgress = total <= 0 ? 100.0f : (float) current / total * 100;
    }

}
