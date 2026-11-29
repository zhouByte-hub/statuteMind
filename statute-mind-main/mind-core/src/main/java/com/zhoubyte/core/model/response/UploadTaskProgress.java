package com.zhoubyte.core.model.response;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

@Data
@AllArgsConstructor
@NoArgsConstructor
public class UploadTaskProgress {

    private String uploadId;
    private String filename;
    private int totalChunk;
    private List<String> chunkList;
    private int progress;

}
