package com.zhoubyte.core.service;

import com.zhoubyte.core.model.response.FileMergeResponse;
import com.zhoubyte.core.model.response.ImportTaskResponse;
import com.zhoubyte.core.model.response.ImportTaskStatusResponse;
import com.zhoubyte.core.model.response.ImportTaskLogResponse;
import com.zhoubyte.core.model.request.InitUploadRequest;
import com.zhoubyte.core.model.response.InitUploadResponse;
import com.zhoubyte.core.model.response.UploadTaskProgress;
import com.zhoubyte.s3.UploadState;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.List;

public interface ImportService {


    List<String> supportFileExtensions();

    ImportTaskResponse createImportTask(List<UploadState> fileList, String ip);

    /**
     *  创建分片上传任务
     */
    InitUploadResponse initUploadTask(InitUploadRequest request) throws IOException;

    /**
     * 上传分片，返回分片的MD5值
     */
    String uploadFileChunk(String uploadId, int chunkIndex, String chunkMd5, MultipartFile file) throws IOException;

    /**
     * 合并文件分片，返回文件路径
     */
    FileMergeResponse fileChunkMerge(String uploadId) throws IOException;

    /**
     * 查看分片任务进度
     */
    UploadTaskProgress uploadTaskProgress(String uploadId) throws IOException;

    /**
     * 查询导入任务解析状态
     */
    ImportTaskStatusResponse importTaskStatus(String taskId);

    /**
     * 导入任务台账：最近任务列表（按创建时间倒序）
     */
    List<ImportTaskLogResponse> importTaskLogs(int limit);
}
