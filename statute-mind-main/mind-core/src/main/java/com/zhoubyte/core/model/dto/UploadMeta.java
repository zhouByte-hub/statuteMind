package com.zhoubyte.core.model.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@AllArgsConstructor
@NoArgsConstructor
public class UploadMeta {

    private String filename;            // 文件名
    private long fileSize;              // 文件总大小
    private int totalChunk;             // 总分片数
    private int chunkSize;              // 每个分片的大小
    private String md5;                 // 文件的MD5值

}
