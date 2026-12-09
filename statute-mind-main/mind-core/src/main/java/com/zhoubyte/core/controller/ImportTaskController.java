package com.zhoubyte.core.controller;

import com.zhoubyte.core.model.Result;
import com.zhoubyte.core.model.request.ImportTaskQuery;
import com.zhoubyte.core.service.ImportTaskService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

@RestController
@RequestMapping(value = "/importTask")
@RequiredArgsConstructor
public class ImportTaskController {

    private final ImportTaskService importTaskService;

    @PostMapping(value = "/task:list")
    public Result importTaskList(@RequestBody ImportTaskQuery importTaskQuery) {
        return Result.success(importTaskService.importTaskList(importTaskQuery));
    }


    @GetMapping(value = "/logs/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter streamImportLogs(@RequestParam("taskId") String taskId) {
        return importTaskService.streamImportLogs(taskId);
    }
}
