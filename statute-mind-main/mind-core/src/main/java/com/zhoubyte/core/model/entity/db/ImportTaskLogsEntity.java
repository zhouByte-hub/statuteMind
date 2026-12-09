package com.zhoubyte.core.model.entity.db;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

@TableName("import_task_logs")
@Data
@AllArgsConstructor
@NoArgsConstructor
public class ImportTaskLogsEntity {

    @TableId(value = "id", type = IdType.ASSIGN_UUID)
    private String id;

    @TableField("filename")
    private String filename;

    @TableField("task_id")
    private String taskId;

    @TableField("contnet")
    private String content;

    @TableField("log_type")
    private String logType;

    @TableField("create_time")
    private LocalDateTime createTime;

    @TableField("update_time")
    private LocalDateTime updateTime;

}
