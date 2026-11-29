package com.zhoubyte.core.service;

import com.zhoubyte.core.model.response.FileMergeResponse;
import com.zhoubyte.core.model.response.ImportTaskResponse;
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

//    List<ImportTaskResponse> parseStart(List<UploadState> fileList, String ip);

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
}
