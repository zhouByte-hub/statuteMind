package com.zhoubyte.s3;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@AllArgsConstructor
@NoArgsConstructor
public class UploadState {

    private String key;
    private String absolutePath;
    private String filename;

}
