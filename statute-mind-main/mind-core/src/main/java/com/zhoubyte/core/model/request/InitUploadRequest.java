package com.zhoubyte.core.model.request;

import lombok.Data;

@Data
public class InitUploadRequest {

    private String filename;            // 文件名称
    private long fileSize;              // 文件大小
    private int totalChunk;             // 总分片数
    private int chunkSize;              // 每个分片的大小
    private String md5;                 // 文件的MD5

}
