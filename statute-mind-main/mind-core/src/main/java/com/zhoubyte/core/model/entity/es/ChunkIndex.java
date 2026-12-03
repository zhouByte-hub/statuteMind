package com.zhoubyte.core.model.entity.es;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.experimental.Accessors;

import java.util.List;
import java.util.Map;


@Data
@AllArgsConstructor
@NoArgsConstructor
@Accessors(chain = true)
@Builder
public class ChunkIndex {

    private String chunkId;                     // 分片ID（ES文档 _id）

    private String title;                       // 分段标题

    private String sourceFile;                  // 源文件名

    private String targetFile;                  // 上传后存储的文件名

    private String content;                     // 分片内容（match_only_text）

    private String contentTok;                  // 支持搜索的内容转换（ik_max_word / ik_smart）

    private Map<String, Double> sparse;         // 根据contentTok推算出的稀疏数组（rank_features）

    private float[] embedding;                  // 分片内容向量（dense_vector 7维cosine）

    private String blockType;                   // 分片类型

    private String sectionPath;                 // 分片路径

    private List<String> bindPicture;           // 相应的图片信息

}
