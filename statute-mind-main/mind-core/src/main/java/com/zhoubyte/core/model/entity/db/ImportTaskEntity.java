package com.zhoubyte.core.model.entity.db;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.zhoubyte.core.model.enums.ImportTaskStatus;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

@Data
@AllArgsConstructor
@NoArgsConstructor
@TableName("import_task")
public class ImportTaskEntity {

    @TableId(value = "task_id", type = IdType.ASSIGN_UUID)
    private String taskId;

    @TableField("submit_ip")
    private String submitIp;

    @TableField("upload_files_json")
    private String uploadFilesJson;

    @TableField("create_time")
    private LocalDateTime createTIme;

    @TableField("update_time")
    private LocalDateTime updateTime;

    @TableField("task_status")
    private ImportTaskStatus taskStatus;

    @TableField("msg")
    private String msg;

    @TableField("failed_count")
    private int failedCount;

    @TableField(exist = false)
    private List<Map<String, String>> fileList;


    public void updateTaskStatus(ImportTaskStatus taskStatus) {
        if(taskStatus == ImportTaskStatus.INVOKE && this.getTaskStatus() != ImportTaskStatus.UN_INVOKE) {
            throw new RuntimeException("当前任务无法启动，当前任务处于：" + this.getTaskStatus());
        }
        // 关闭任务但是任务状态即不是执行中，也不是重新执行
        if(taskStatus == ImportTaskStatus.END
                && this.getTaskStatus() != ImportTaskStatus.INVOKE && this.getTaskStatus() != ImportTaskStatus.RE_INVOKE) {
            throw new RuntimeException("任务无法结束，当前任务处于：" + this.getTaskStatus());
        }
        // 重启任务但是任务状态未结束
        if(taskStatus == ImportTaskStatus.RE_INVOKE && this.getTaskStatus() != ImportTaskStatus.END) {
            throw new RuntimeException("无法重新执行，当前任务处于：" + this.getTaskStatus());
        }
        // 任务标记错误但是当前任务为运行
        if(taskStatus == ImportTaskStatus.ERROR && this.getTaskStatus() != ImportTaskStatus.INVOKE) {
            throw new RuntimeException("未执行的任务无法切换为错误态");
        }
        this.setTaskStatus(taskStatus);
    }

}
