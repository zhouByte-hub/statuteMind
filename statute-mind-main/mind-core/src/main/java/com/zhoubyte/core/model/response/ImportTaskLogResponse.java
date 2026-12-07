package com.zhoubyte.core.model.response;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * 导入任务台账响应：任务列表页展示用
 */
@Data
@AllArgsConstructor
@NoArgsConstructor
public class ImportTaskLogResponse {

    private String taskId;
    private String taskStatus;      // UN_INVOKE / INVOKE / END / RE_INVOKE / ERROR
    private int failedCount;        // 解析失败的文件数
    private List<String> filenames; // 任务包含的导入文件名
    private String msg;             // 失败明细（filename → 错误信息的 JSON）
    private String createTime;      // 任务创建时间
    private String updateTime;      // 最近状态变更时间

}
