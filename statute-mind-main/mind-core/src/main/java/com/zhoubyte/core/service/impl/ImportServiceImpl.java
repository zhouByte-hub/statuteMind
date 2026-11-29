package com.zhoubyte.core.service.impl;

import com.zhoubyte.block.ParsedDocument;
import com.zhoubyte.chunk.StructureAwareChunk;
import com.zhoubyte.config.ImportProperties;
import com.zhoubyte.context.ScorpioContext;
import com.zhoubyte.context.parseContext.DocumentParseContext;
import com.zhoubyte.core.common.RedisConstant;
import com.zhoubyte.core.model.dto.ImportTaskStatus;
import com.zhoubyte.core.model.entity.ChunkEntity;
import com.zhoubyte.core.model.entity.ImportTaskEntity;
import com.zhoubyte.core.model.response.FileMergeResponse;
import com.zhoubyte.core.model.response.ImportTaskResponse;
import com.zhoubyte.core.repository.db.ImportTaskMapper;
import com.zhoubyte.core.service.ImportService;
import com.zhoubyte.parser.ParserRouter;
import com.zhoubyte.s3.FileStorageService;
import com.zhoubyte.core.model.dto.UploadMeta;
import com.zhoubyte.core.model.request.InitUploadRequest;
import com.zhoubyte.core.model.response.InitUploadResponse;
import com.zhoubyte.core.model.response.UploadTaskProgress;
import com.zhoubyte.s3.UploadFileMetadata;
import com.zhoubyte.s3.UploadState;
import com.zhoubyte.utils.SimpleTokenizer;
import com.zhoubyte.utils.SparseEncoder;
import io.micrometer.common.util.StringUtils;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.connection.stream.MapRecord;
import org.springframework.data.redis.connection.stream.RecordId;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.util.DigestUtils;
import org.springframework.web.multipart.MultipartFile;
import tools.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.Duration;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.stream.Stream;

@Service
@Slf4j
@RequiredArgsConstructor
public class ImportServiceImpl implements ImportService {

    private final FileStorageService fileStorageService;
    private final ImportProperties importProperties;
    private final RedisTemplate<String, Object> redisTemplate;
    private final ImportTaskMapper importTaskMapper;

    private final ObjectMapper objectMapper = new ObjectMapper();
    private static final String TEMP_CHUNK_PATH = "chunks";
    private static final String MERGE_PATH = "files";

    @Override
    public List<String> supportFileExtensions() {
        return importProperties.getSupport();
    }

    @Override
    public ImportTaskResponse createImportTask(List<UploadState> fileList, String ip) {
        if(fileList == null || fileList.isEmpty()) {
            throw new RuntimeException("已导入的文件列表不能为空");
        }
        String uploadedFileJson = objectMapper.writeValueAsString(fileList);
        ImportTaskEntity taskEntity = new ImportTaskEntity();
        taskEntity.setSubmitIp(ip);
        taskEntity.setUploadFilesJson(uploadedFileJson);
        taskEntity.setTaskStatus(ImportTaskStatus.UN_INVOKE);
        int saveResult = importTaskMapper.insert(taskEntity);
        if(saveResult <= 0) {
            throw new RuntimeException("导入任务创建失败");
        }
        MapRecord<String, String, String> message = MapRecord.create(
                RedisConstant.IMPORT_STREAM_KEY,
                Map.of("uploadedFileList", uploadedFileJson, "clientIp", ip));
        RecordId recordId = redisTemplate.opsForStream().add(message);
        return new ImportTaskResponse(taskEntity.getTaskId(), recordId.getValue());
    }

    @Override
    public InitUploadResponse initUploadTask(InitUploadRequest uploadRequest) throws IOException {
        if(StringUtils.isEmpty(uploadRequest.getFilename())) {
            throw new RuntimeException("文件名不能为空");
        }
        boolean illegalFilename = Stream.of("..", "\\", "/")
                .anyMatch(item -> uploadRequest.getFilename().contains(item));
        if(illegalFilename) {
            throw new RuntimeException("文件名存在非法字符");
        }
        if(uploadRequest.getFileSize() <= 0 || uploadRequest.getTotalChunk() <= 0) {
            throw new RuntimeException("请检查文件大小或者分片大小");
        }
        if(uploadRequest.getMd5() == null || !uploadRequest.getMd5().matches("^[a-zA-Z0-9]{32}")) {
            throw new RuntimeException("非法的MD5值");
        }
        byte[] md5Bytes = (uploadRequest.getMd5() + "|" + uploadRequest.getFilename() + "|" + uploadRequest.getFileSize()).getBytes(StandardCharsets.UTF_8);
        String uploadId = DigestUtils.md5DigestAsHex(md5Bytes);
        // 临时文件目录
        String uploadTempPath = importProperties.getUploadTempPath();
        // 判断文件是否完成上传并且合并
        Path mergedFilePath = Path.of(uploadTempPath, MERGE_PATH, uploadRequest.getFilename());
        if(Files.exists(mergedFilePath) && DigestUtils.md5DigestAsHex(Files.readAllBytes(mergedFilePath)).equals(uploadRequest.getMd5())) {
            return new InitUploadResponse(uploadId, List.of(), true);
        }
        // 创建分片上传任务
        Path tempChunkPath = Path.of(uploadTempPath, TEMP_CHUNK_PATH, uploadId);
        Files.createDirectories(tempChunkPath);
        // 写入分片原数据
        UploadMeta uploadMeta = new UploadMeta(uploadRequest.getFilename(), uploadRequest.getFileSize(), uploadRequest.getTotalChunk(), uploadRequest.getChunkSize(), uploadRequest.getMd5());
        Path metaPath = tempChunkPath.resolve("meta.json");
        Files.writeString(metaPath, objectMapper.writeValueAsString(uploadMeta), StandardCharsets.UTF_8);
        // 获取已经上传过的分片信息，方便断点续传
        List<String> uploadedChunkList = this.uploadedChunkList(tempChunkPath);

        log.info("uploadId:{}, filename:{}", uploadId, uploadRequest.getFilename());
        return new InitUploadResponse(uploadId, uploadedChunkList, false);
    }

    @Override
    public String uploadFileChunk(String uploadId, int chunkIndex, String chunkMd5, MultipartFile file) throws IOException {
        if(this.checkUploadValid(uploadId)) {
            throw new RuntimeException("上传任务不存在或已被清理，请重新初始化");
        }
        if(chunkIndex < 0) {
            throw new RuntimeException("分片编号不合法，分片编号为：" + chunkIndex);
        }
        Path tempChunkPath = Path.of(importProperties.getUploadTempPath(), TEMP_CHUNK_PATH, uploadId, chunkIndex + ".part");
        // 默认不存在则创建，存在则清空内容并覆盖
        file.transferTo(tempChunkPath);
        if(!StringUtils.isEmpty(chunkMd5) && !DigestUtils.md5DigestAsHex(Files.readAllBytes(tempChunkPath)).equals(chunkMd5)) {
            Files.deleteIfExists(tempChunkPath);
            throw new RuntimeException("分片:" + chunkIndex + " MD5值校验失败");
        }
        log.info("分片:{}上传成功, uploadId={}, chunkSize={}", chunkIndex, uploadId, file.getSize());
        return chunkMd5;
    }

    @Override
    public FileMergeResponse fileChunkMerge(String uploadId) throws IOException {
        if(this.checkUploadValid(uploadId)) {
            throw new RuntimeException("上传任务不存在或已被清理，请重新初始化");
        }
        // 加锁开始合并文件
        String lockName = RedisConstant.IMPORT_LOCK + uploadId;
        Boolean lock = redisTemplate.opsForValue().setIfAbsent(lockName, "1", Duration.ofMinutes(importProperties.getTaskLockTime()));
        Path mergedFilePath;
        long mergeFileSize = 0;
        String uploadTempPath = importProperties.getUploadTempPath();
        if(lock) {
            // 检验分片数据
            Path chunkFilePath = Path.of(uploadTempPath, TEMP_CHUNK_PATH, uploadId);
            Path metaPath = chunkFilePath.resolve("meta.json");
            if(!Files.exists(metaPath)) {
                throw new RuntimeException(uploadId + "分片原信息不存在");
            }
            UploadMeta uploadMeta = objectMapper.readValue(metaPath, UploadMeta.class);
            List<String> uploadedChunkList = this.uploadedChunkList(chunkFilePath);
            if(uploadedChunkList == null || uploadedChunkList.size() != uploadMeta.getTotalChunk()) {
                throw new RuntimeException("分片不完整，已上传到分片数与期望值不一致");
            }
            // 创建合并文件
            Path mergePath = Path.of(uploadTempPath, MERGE_PATH, uploadId);
            Files.createDirectories(mergePath);
            mergedFilePath = mergePath.resolve(uploadMeta.getFilename());
            try(FileChannel meredFileChannel = FileChannel.open(mergedFilePath, StandardOpenOption.CREATE,
                    StandardOpenOption.WRITE, StandardOpenOption.TRUNCATE_EXISTING)){
                for(int part = 0; part < uploadMeta.getTotalChunk(); part++) {
                    Path chunkPath = chunkFilePath.resolve(part + ".part");
                    try(FileChannel chunkFileChannel = FileChannel.open(chunkPath, StandardOpenOption.READ)){
                        long position = 0, size = chunkFileChannel.size();
                        while(position < size) {
                            position += chunkFileChannel.transferTo(position, size - position, meredFileChannel);
                        }
                        mergeFileSize += size;
                    }catch (IOException e) {
                        throw new RuntimeException(chunkPath.getFileName() + "打开失败");
                    }
                }
                // 将合并的文件进行MD5校验
                if(!DigestUtils.md5DigestAsHex(Files.readAllBytes(mergedFilePath)).equals(uploadMeta.getMd5())) {
                    Files.deleteIfExists(mergedFilePath);
                    throw new RuntimeException("合并后文件MD5值校验不一致");
                }
                Files.deleteIfExists(chunkFilePath); // 清理分片目录
            }catch (IOException e) {
                throw new RuntimeException("文件合并失败", e);
            }finally {
                redisTemplate.delete(lockName);
            }
        }else {
            throw new RuntimeException("当前文件正在合并，请不要重复提交合并任务");
        }
        // 上传文件服务器
        UploadState state = fileStorageService.upload(mergedFilePath);
        // 删除合并文件
        if(Files.deleteIfExists(mergedFilePath)) {
            log.info("合并并上传完成，删除临时合并文件");
        }
        return new FileMergeResponse(mergedFilePath.getFileName().toString(), mergeFileSize, state.getAbsolutePath());
    }

    @Override
    public UploadTaskProgress uploadTaskProgress(String uploadId) throws IOException {
        if(this.checkUploadValid(uploadId)) {
            return new UploadTaskProgress(uploadId, null, 0, List.of(), 100);
        }
        Path tempChunkPath = Path.of(importProperties.getUploadTempPath(), TEMP_CHUNK_PATH, uploadId);
        UploadMeta uploadMeta = objectMapper.readValue(Files.readString(tempChunkPath.resolve("meat.json")), UploadMeta.class);
        List<String> uploadedChunkList = this.uploadedChunkList(tempChunkPath);
        int progress = (uploadedChunkList.size() / uploadMeta.getTotalChunk()) * 100;
        return new UploadTaskProgress(uploadId, uploadMeta.getFilename(), uploadMeta.getTotalChunk(), uploadedChunkList, progress);
    }


    private List<String> uploadedChunkList(Path chunkPath) {
        List<String> result;
        try(Stream<Path> files = Files.list(chunkPath)) {
            result = files.map(item -> item.getFileName().toString()).filter(filename -> filename.endsWith(".part")).toList();
        }catch (IOException e) {
            throw new RuntimeException("扫描文件书失败", e);
        }
        return result;
    }

    // 检察分片目录是否存在
    private boolean checkUploadValid(String uploadId) {
        if(StringUtils.isEmpty(uploadId) || !"^[a-zA-Z0-9]{32}".matches(uploadId)) {
            return true;
        }
        Path tempChunkPath = Path.of(importProperties.getUploadTempPath(), TEMP_CHUNK_PATH, uploadId);
        return !Files.exists(tempChunkPath);
    }
}
