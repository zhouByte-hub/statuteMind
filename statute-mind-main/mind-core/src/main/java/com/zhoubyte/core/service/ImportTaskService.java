package com.zhoubyte.core.service;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.spring.service.IService;
import com.zhoubyte.core.model.entity.db.ImportTaskEntity;
import com.zhoubyte.core.model.request.ImportTaskQuery;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

public interface ImportTaskService extends IService<ImportTaskEntity> {

    Page<ImportTaskEntity> importTaskList(ImportTaskQuery taskQuery);

    SseEmitter streamImportLogs(String taskId);
}
