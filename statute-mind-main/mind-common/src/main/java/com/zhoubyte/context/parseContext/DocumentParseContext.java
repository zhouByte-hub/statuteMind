package com.zhoubyte.context.parseContext;

import software.amazon.awssdk.utils.StringUtils;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;
import java.util.function.Function;

/**
 * 提供对文档解析上下文的操作
 */
public class DocumentParseContext {

    // Map<taskId, Map<documentName, List<DocumentParseStep>>>
    private final ConcurrentHashMap<String, Map<String, List<DocumentParseStep>>> parseStepContext = new ConcurrentHashMap<>();

    private DocumentParseContext(){
    }

    public static DocumentParseContext instanceContext() {
        return new DocumentParseContext();
    }

    /**
     * 获取指定任务的步骤记录容器，不存在则创建
     */
    private Map<String, List<DocumentParseStep>> taskRecord(String taskId) {
        if(StringUtils.isEmpty(taskId)) {
            throw new IllegalArgumentException("taskId不能为空");
        }
        return parseStepContext.computeIfAbsent(taskId, key -> new ConcurrentHashMap<>());
    }

    public DocumentParseStep initParseStep(String taskId, String documentName, String stepName) {
        if(StringUtils.isEmpty(documentName) || StringUtils.isEmpty(stepName)) {
            return null;
        }
        Map<String, List<DocumentParseStep>> documentParseRecord = taskRecord(taskId);
        List<DocumentParseStep> documentParseSteps = documentParseRecord.computeIfAbsent(documentName, key -> new CopyOnWriteArrayList<>());
        DocumentParseStep parseStep = documentParseSteps.stream()
                .filter(step -> stepName.equals(step.getStepName()))
                .findFirst().orElse(null);
        if(parseStep == null) {
            parseStep = new DocumentParseStep(stepName);
            documentParseSteps.add(parseStep);
        }
        return parseStep;
    }


    /**
     * 添加子步骤：将步骤添加到对应的父级步骤下
     */
    public DocumentParseStep addStep(String taskId, String documentName, String parentStepId, String stepName) {
        if(StringUtils.isEmpty(stepName)) {
            throw new IllegalArgumentException("StepName不能为空");
        }
        Map<String, List<DocumentParseStep>> documentParseRecord = taskRecord(taskId);
        List<DocumentParseStep> documentParseSteps = documentParseRecord.get(documentName);
        if(documentParseSteps == null) {
            return this.initParseStep(taskId, documentName, stepName);
        }
        DocumentParseStep parentStepNode = this.findParentStepNode(documentParseSteps, parentStepId);
        if(parentStepNode == null) {
            throw new RuntimeException("未找到父级步骤信息");
        }
        DocumentParseStep subParseStep = new DocumentParseStep(stepName);
        subParseStep.setOrder(parentStepNode.getOrder() + 1);
        parentStepNode.getSubStep().add(subParseStep);
        return subParseStep;
    }

    private DocumentParseStep findParentStepNode(List<DocumentParseStep> documentParseSteps, String parentId) {
        if(documentParseSteps == null || documentParseSteps.isEmpty()) {
            return null;
        }
        for (DocumentParseStep documentParseStep : documentParseSteps) {
            if(documentParseStep.getStepId().equals(parentId)) {
                return documentParseStep;
            }
            DocumentParseStep found = findParentStepNode(documentParseStep.getSubStep(), parentId);
            if(found != null) {
                return found;
            }
        }
        return null;
    }

    /**
     *  添加子步骤
     *  recursion = true：将步骤添加到末尾步骤到子步骤中
     *  recursion = false：将步骤添加到步骤列表到末尾
     */
    public DocumentParseStep addStep(String taskId, String documentName, String stepName, boolean recursion) {
        if(StringUtils.isEmpty(stepName)) {
            throw new RuntimeException("StepName不能为空");
        }
        Map<String, List<DocumentParseStep>> documentParseRecord = taskRecord(taskId);
        List<DocumentParseStep> topSteps = documentParseRecord.get(documentName);
        if(topSteps == null) {
            return this.initParseStep(taskId, documentName, stepName);
        }
        DocumentParseStep documentParseStep = new DocumentParseStep(stepName);
        if(recursion) {
            // 寻找最末尾的步骤节点，将新步骤追加到其子步骤中
            DocumentParseStep lastNode = this.findLastNode(topSteps);
            if(lastNode == null) {
                topSteps.add(documentParseStep);
            }else {
                documentParseStep.setOrder(lastNode.getOrder() + 1);
                lastNode.getSubStep().add(documentParseStep);
            }
        }else {
            topSteps.add(documentParseStep);
        }
        return documentParseStep;
    }

    /**
     *  执行步骤模板方法：统一处理步骤的创建、开始、成功与失败标记，业务逻辑只需关注执行本身
     */
    public <T> T executeStep(String taskId, String documentName, String stepName, Function<DocumentParseStep, T> action, boolean recursion) {
        DocumentParseStep parseStep = this.addStep(taskId, documentName, stepName, recursion);
        parseStep.start();
        try {
            T result = action.apply(parseStep);
            parseStep.complete();
            return result;
        } catch (Exception e) {
            parseStep.fail(e.getMessage() != null ? e.getMessage() : e.getClass().getSimpleName());
            throw e;
        }
    }

    public void executeStep(String taskId, String documentName, String stepName, Consumer<DocumentParseStep> action, boolean recursion) {
        DocumentParseStep parseStep = this.addStep(taskId, documentName, stepName, recursion);
        parseStep.start();
        try {
            action.accept(parseStep);
            parseStep.complete();
        } catch (Exception e) {
            parseStep.fail(e.getMessage() != null ? e.getMessage() : e.getClass().getSimpleName());
            throw e;
        }
    }

    private DocumentParseStep findLastNode(List<DocumentParseStep> documentParseSteps) {
        if(documentParseSteps == null || documentParseSteps.isEmpty()) {
            return null;
        }
        // 获取最后一个步骤
        DocumentParseStep lastDocumentParseStep = documentParseSteps.getLast();
        if(lastDocumentParseStep.getSubStep() != null && !lastDocumentParseStep.getSubStep().isEmpty()) {
            lastDocumentParseStep = findLastNode(lastDocumentParseStep.getSubStep());
        }
        return lastDocumentParseStep;
    }


    public void removeContext(String taskId) {
        if(StringUtils.isEmpty(taskId)) {
            return;
        }
        parseStepContext.remove(taskId);
    }

    public void clear() {
        parseStepContext.clear();
    }


    public List<DocumentParseStep> findParseStep(String taskId, String documentName) {
        Map<String, List<DocumentParseStep>> context = parseStepContext.get(taskId);
        if(context == null || !context.containsKey(documentName)) {
            return List.of();
        }
        return context.get(documentName);
    }


    public Map<String, List<DocumentParseStep>> findTaskParseStep(String taskId) {
        Map<String, List<DocumentParseStep>> context = parseStepContext.get(taskId);
        return context == null ? Map.of() : context;
    }


}
