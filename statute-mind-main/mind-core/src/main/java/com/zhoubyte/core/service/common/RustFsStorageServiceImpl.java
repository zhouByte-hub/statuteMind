package com.zhoubyte.core.service.common;

import com.zhoubyte.core.config.RustFsConfig;
import com.zhoubyte.s3.FileStorageService;
import com.zhoubyte.s3.UploadFileMetadata;
import com.zhoubyte.s3.UploadState;
import io.micrometer.common.util.StringUtils;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import software.amazon.awssdk.core.ResponseInputStream;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.GetObjectRequest;
import software.amazon.awssdk.services.s3.model.GetObjectResponse;
import software.amazon.awssdk.services.s3.model.HeadObjectRequest;
import software.amazon.awssdk.services.s3.model.HeadObjectResponse;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Slf4j
public class RustFsStorageServiceImpl implements FileStorageService {

    private static final String OBJECT_PREFIX = "import";

    private final S3Client s3Client;
    private final RustFsConfig rustFsConfig;


    @Override
    public UploadState upload(byte[] data, String fileName) {
        if(fileName == null || fileName.lastIndexOf('.') == 0) {
            throw new RuntimeException("文件名存在错误，filename=" + fileName);
        }
        // 获取文件后缀
        String extension = fileName.substring(fileName.lastIndexOf('.') + 1);
        fileName = UUID.randomUUID().toString().replace("-", "");
        Path path = Path.of(OBJECT_PREFIX, extension, fileName + "." + extension);
        // 上传
        String key = path.getFileName().toString();
        s3Client.putObject(request -> request
                .bucket(rustFsConfig.getBucketName())
                .key(key), RequestBody.fromBytes(data));
        Path uploadFilePath = Path.of(rustFsConfig.getEndpoint(), rustFsConfig.getBucketName(), key);
        return new UploadState(key, uploadFilePath.toString(), fileName + "." + extension);
    }

    @Override
    public UploadState upload(Path path) {
        if(path == null || !Files.exists(path)) {
            log.error("path = {}", path);
            throw new RuntimeException("上传的文件不存在或路径错误");
        }
        try{
            byte[] bytes = Files.readAllBytes(path);
            return this.upload(bytes, path.getFileName().toString());
        }catch (IOException e) {
            throw new RuntimeException("读取目标文件失败", e);
        }
    }

    @Override
    public UploadFileMetadata getUploadFileMetadata(String key) {
        if(StringUtils.isEmpty(key)) {
            throw new RuntimeException("key不能为空");
        }
        HeadObjectRequest headObjectRequest = HeadObjectRequest.builder()
                .bucket(rustFsConfig.getBucketName())
                .key(key)
                .build();
        HeadObjectResponse headObjectResponse = s3Client.headObject(headObjectRequest);
        if(headObjectRequest == null) {
            throw new RuntimeException("key在文件服务器中不存在");
        }
        UploadFileMetadata metadata = new UploadFileMetadata();
        String filename = key.substring(key.lastIndexOf("/") + 1);
        metadata.setFilename(filename);
        metadata.setContentEncode(headObjectResponse.contentEncoding());
        metadata.setContentLanguage(headObjectResponse.contentLanguage());
        metadata.setContentLength(headObjectResponse.contentLength());
        metadata.setContentType(headObjectResponse.contentType());
        // S3 SDK 返回 Instant（UTC），需指定时区转 LocalDateTime，不能直接 LocalDateTime.from(instant)
        metadata.setLastModified(LocalDateTime.ofInstant(headObjectResponse.lastModified(), ZoneId.systemDefault()));
        metadata.setMetadata(headObjectResponse.metadata());
        return metadata;
    }

    @Override
    public byte[] getFileContent(String key) {
        if(StringUtils.isEmpty(key)) {
            throw new RuntimeException("key不能为空");
        }
        GetObjectRequest getObjectRequest = GetObjectRequest.builder()
                .bucket(rustFsConfig.getBucketName())
                .key(key)
                .build();
        try(ResponseInputStream<GetObjectResponse> inputStream = s3Client.getObject(getObjectRequest)) {
            return inputStream.readAllBytes();
        }catch (Exception e) {
            throw new RuntimeException("读取目标文件失败，key=" + key);
        }
    }

}
