package com.zhoubyte.core.model.response;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 导入任务状态查询响应：供前端轮询展示解析进度
 */
@Data
@AllArgsConstructor
@NoArgsConstructor
public class ImportTaskStatusResponse {

    private String taskId;
    private String taskStatus;      // UN_INVOKE / INVOKE / END / RE_INVOKE / ERROR
    private int failedCount;        // 解析失败的文件数
    private String msg;             // 失败明细（filename → 错误信息的 JSON）
    private String updateTime;      // 最近状态变更时间

}
