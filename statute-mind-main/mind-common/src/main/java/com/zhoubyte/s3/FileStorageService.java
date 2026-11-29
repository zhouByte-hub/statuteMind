package com.zhoubyte.s3;


import java.nio.file.Path;

public interface FileStorageService {

    /**
     *  单文件直接上传，返回文件服务器路径
     */
    UploadState upload(byte[] data, String fileName);

    /**
     * 单文件上传，返回文件服务器路径
     */
    UploadState upload(Path path);

    /**
     * 获取文件的元信息
     */
    UploadFileMetadata getUploadFileMetadata(String key);

    /**
     * 获取文件的字节数据
     */
    byte[] getFileContent(String key);

}
