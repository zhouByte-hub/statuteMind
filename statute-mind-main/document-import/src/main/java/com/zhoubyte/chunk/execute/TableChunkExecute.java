package com.zhoubyte.chunk.execute;

import com.zhoubyte.block.Block;
import com.zhoubyte.block.BlockType;
import com.zhoubyte.chunk.ChunkResult;
import com.zhoubyte.config.ChunkProperties;
import com.zhoubyte.utils.MarkdownUtils;
import io.micrometer.common.util.StringUtils;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.LinkedList;
import java.util.List;

@Component("tableChunkExecute")
@Slf4j
public class TableChunkExecute implements ChunkExecute{


    @Override
    public List<ChunkResult> blockToChunk(Block block, String sectionPath, ChunkProperties properties) {
        String text = block.getText();
        if(StringUtils.isEmpty(text))  {
            return List.of();
        }
        List<String> group = text.length() > properties.getMaxTableChars()
                ? MarkdownUtils.splitTable(text, properties.getMaxTableChars()) : List.of(text);

        if(group.isEmpty()) {
            // 如果解析失败，但内容超出长度，则截断分组
            group = this.truncateGroupWhenParseFailed(text, properties.getMaxTableChars());
        }
        return group.stream().map(item -> {
            ChunkResult chunkResult = new ChunkResult();
            chunkResult.setContent(item);
            chunkResult.setBlockType(BlockType.TABLE.name());
            chunkResult.setSectionPath(sectionPath);
            chunkResult.setTitle(sectionPath);
            return chunkResult;
        }).toList();
    }

    @Override
    public boolean support(String content) {
        try{
            return BlockType.valueOf(content) == BlockType.TABLE;
        }catch (Exception e) {
            log.error("TableChunkExecute.support 方法解析失败", e);
            return false;
        }
    }

    private List<String> truncateGroupWhenParseFailed(String text, int chunkSize) {
        List<String> group = new LinkedList<>();
        for(int i = 0; i < text.length(); i += chunkSize) {
            group.add(text.substring(i, Math.min(text.length(), i + chunkSize)));
        }
        return group;
    }
}
