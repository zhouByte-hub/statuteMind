package com.zhoubyte.core.model.response;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

@Data
@AllArgsConstructor
@NoArgsConstructor
public class InitUploadResponse {

    private String uploadId;
    private List<String> uploadedChunks;
    private boolean merged;

}
