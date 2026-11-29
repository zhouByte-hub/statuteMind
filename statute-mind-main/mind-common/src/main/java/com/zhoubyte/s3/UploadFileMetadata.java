package com.zhoubyte.s3;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import java.util.Map;

@AllArgsConstructor
@Data
@NoArgsConstructor
public class UploadFileMetadata {

    private String filename;
    private long contentLength;
    private String contentType;
    private LocalDateTime lastModified;
    private String contentEncode;
    private String contentLanguage;
    private Map<String, String> metadata;
}
