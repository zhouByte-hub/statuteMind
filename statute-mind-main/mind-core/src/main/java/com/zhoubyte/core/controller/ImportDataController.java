package com.zhoubyte.core.controller;

import com.zhoubyte.core.model.Result;
import com.zhoubyte.core.model.request.ImportTaskQuery;
import com.zhoubyte.core.service.ImportService;
import com.zhoubyte.core.utils.ClientIpUtils;
import com.zhoubyte.core.model.request.InitUploadRequest;
import com.zhoubyte.s3.UploadState;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.util.List;

@RestController
@RequestMapping(value = "/import")
@RequiredArgsConstructor
public class ImportDataController {

    private final ImportService importService;

    @GetMapping(value = "/supportFile")
    public Result supportFileExtensions() {
        return Result.success(importService.supportFileExtensions());
    }

    @PostMapping(value = "/task:start")
    public Result importFile(@RequestBody List<UploadState> fileList, HttpServletRequest request) {
        if (fileList == null || fileList.isEmpty()) {
            throw new IllegalArgumentException("需要导入的文件不能为空");
        }
        String clientIp = ClientIpUtils.getClientIp(request);
        return Result.success(importService.createImportTask(fileList, clientIp));
    }

    @PostMapping(value = "/uploadTask:init")
    public Result initUploadTask(@RequestBody InitUploadRequest uploadRequest) {
        try {
            return Result.success(importService.initUploadTask(uploadRequest));
        } catch (Exception e) {
            return Result.failed(HttpStatus.BAD_REQUEST.value(), e.getMessage());
        }
    }

    @PostMapping(value = "/uploadFileChunk")
    public Result uploadFileChunk(@RequestParam("uploadId") String uploadId,
                                  @RequestParam("chunkIndex") int chunkIndex,
                                  @RequestParam("md5") String chunkMd5,
                                  @RequestParam("file") MultipartFile file) {
        try {
            return Result.success(importService.uploadFileChunk(uploadId, chunkIndex, chunkMd5, file));
        } catch (Exception e) {
            return Result.failed(HttpStatus.BAD_REQUEST.value(), e.getMessage());
        }
    }

    @PostMapping(value = "/uploadFileChunk:merge")
    public Result mergeUploadFileChunk(@RequestParam("uploadId") String uploadId) {
        try {
            return Result.success(importService.fileChunkMerge(uploadId));
        } catch (Exception e) {
            return Result.failed(HttpStatus.BAD_REQUEST.value(), e.getMessage());
        }
    }

    @GetMapping(value = "/progress")
    public Result importTaskStatus(@RequestParam("taskId") String taskId) {
        try {
            return Result.success(importService.uploadTaskProgress(taskId));
        } catch (Exception e) {
            return Result.failed(HttpStatus.BAD_REQUEST.value(), e.getMessage());
        }
    }


    @PostMapping(value = "/task:list")
    public Result importTaskList(@RequestBody ImportTaskQuery importTaskQuery) {
        return Result.success(importService.importTaskList(importTaskQuery));
    }

    @GetMapping(value = "/logs/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter streamImportLogs(@RequestParam("taskId") String taskId) {
        return null;
    }


}