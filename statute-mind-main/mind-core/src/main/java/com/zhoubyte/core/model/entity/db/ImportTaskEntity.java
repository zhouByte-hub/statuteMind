package com.zhoubyte.core.model.entity.db;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.zhoubyte.core.model.dto.ImportTaskStatus;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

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

}
