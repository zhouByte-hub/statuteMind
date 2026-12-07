package com.zhoubyte.core.model.response;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@AllArgsConstructor
@NoArgsConstructor
public class FileMergeResponse {

    private String filename;
    private long size;
    private String filePath;
    private String key;         // 文件服务器对象键，创建导入任务（task:start）时回传

}
