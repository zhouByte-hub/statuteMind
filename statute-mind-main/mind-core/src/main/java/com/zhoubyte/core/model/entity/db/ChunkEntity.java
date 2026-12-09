package com.zhoubyte.core.model.entity.db;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.extension.handlers.Jackson3TypeHandler;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.experimental.Accessors;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

@Builder
@NoArgsConstructor
@AllArgsConstructor
@Accessors(chain = true)
@TableName(value = "chunk", autoResultMap = true)
@Data
public class ChunkEntity {

    @TableId(value = "id", type = IdType.ASSIGN_UUID)
    private String id;

    @TableField("title")
    private String title;                       // 分段标题

    @TableField("source_file")
    private String sourceFile;                  // 源文件名

    @TableField("target_file")
    private String targetFile;                  // 上传后存储的文件名

    @TableField("content")
    private String content;                     // 分片内容（match_only_text）

    @TableField("content_tok")
    private String contentTok;                  // 支持搜索的内容转换（ik_max_word / ik_smart）

    @TableField(value = "sparse", typeHandler = Jackson3TypeHandler.class)
    private Map<String, Double> sparse;         // 根据contentTok推算出的稀疏数组（rank_features）

    @TableField(value = "embedding", typeHandler = Jackson3TypeHandler.class)
    private float[] embedding;                  // 分片内容向量（dense_vector 7维cosine）

    @TableField("block_type")
    private String blockType;                   // 分片类型

    @TableField("section_path")
    private String sectionPath;                 // 分片路径

    @TableField(value = "bind_picture", typeHandler = Jackson3TypeHandler.class)
    private List<String> bindPicture;           // 分片绑定的图片描述

    @TableField("create_time")
    private LocalDateTime createTime;

    @TableField("task_id")
    private String taskId;

    @TableField("expired")
    private boolean expired;                    // 是否过期

    @TableField("is_deleted")
    private boolean isDeleted;                  // 是否已删除

}
