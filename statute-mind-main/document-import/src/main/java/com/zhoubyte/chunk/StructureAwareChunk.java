package com.zhoubyte.chunk;

import com.zhoubyte.block.Block;
import com.zhoubyte.block.BlockType;
import com.zhoubyte.block.ParsedDocument;
import com.zhoubyte.chunk.execute.ChunkExecute;
import com.zhoubyte.config.ChunkProperties;
import com.zhoubyte.context.parseContext.DocumentParseContext;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.*;

@Service
@Slf4j
@RequiredArgsConstructor
public class StructureAwareChunk {

    private static final String DEFAULT_SECTION_PATH = "[default]";

    private final ChunkProperties chunkProperties;
    private final List<ChunkExecute> chunkExecutes;

    public List<ChunkResult> chunk(ParsedDocument document, String taskId, DocumentParseContext context) {
        return this.chunk(document, chunkProperties, taskId, context);
    }

    /**
     * 结构化chunk
     */
    public List<ChunkResult> chunk(ParsedDocument document, ChunkProperties chunkProperties, String taskId, DocumentParseContext context) {
        return context.executeStep(taskId, document.getFilename(), "结构化chunk", documentParseStep -> {
            List<ChunkResult> result = new LinkedList<>();
            Deque<int[]> titleStack = new ArrayDeque<>(); // [level, index]
            List<String> titles = new LinkedList<>();
            List<String> pendingPictures = new ArrayList<>(); // 尚未绑定到分片的图片（如出现在文档开头）
            long total = document.getBlocks().size(), current = 1;
            for (Block block : document.getBlocks()) {
                // 如果是标题
                if(BlockType.TITLE == block.getType()) {
                    // 标题级别一般都是【1，2，3，4，5】; 如果当前标题大于上一个标题，则表示一节结束
                    while(!titleStack.isEmpty() && titleStack.peek()[0] >= block.getLevel()) {
                        titleStack.pop();
                    }
                    titles.add(block.getText());
                    titleStack.push(new int[] {block.getLevel(), titles.size() - 1});
                    continue;
                }
                // 如果是图片则绑定到上一个元素上；没有可绑定的分片时先暂存，挂到后续第一个分片
                if(BlockType.IMAGE == block.getType()) {
                    if(!result.isEmpty()) {
                        this.bindPicture(result.getLast(), block.getText());
                    }else {
                        pendingPictures.add(block.getText());
                    }
                    continue;
                }
                String sectionPath = sectionPath(titleStack, titles);
                // 标题语义注入分片内容，避免短分片脱离上下文导致召回失败
                String contextPrefix = DEFAULT_SECTION_PATH.equals(sectionPath) ? "" : sectionPath;
                for (ChunkExecute chunkExecute : chunkExecutes) {
                    if(!chunkExecute.support(block.getType().name())){
                        continue;
                    }
                    List<ChunkResult> chunkResults = chunkExecute.blockToChunk(block, sectionPath, chunkProperties);
                    if(chunkResults.isEmpty()) {
                        continue;
                    }
                    if(!contextPrefix.isEmpty()) {
                        for (ChunkResult chunkResult : chunkResults) {
                            chunkResult.setContent(contextPrefix + "\n" + chunkResult.getContent());
                        }
                    }
                    if(!pendingPictures.isEmpty()) {
                        chunkResults.getFirst().setBindPictures(new ArrayList<>(pendingPictures));
                        pendingPictures.clear();
                    }
                    result.addAll(chunkResults);
                }
                documentParseStep.progress(current++, total);
            }
            // 收尾：仍有未绑定的图片则挂到最后一个分片
            if(!pendingPictures.isEmpty() && !result.isEmpty()) {
                List<String> lastPictures = result.getLast().getBindPictures();
                if(lastPictures != null) {
                    pendingPictures.addAll(lastPictures);
                }
                result.getLast().setBindPictures(pendingPictures);
                pendingPictures.clear();
            }
            if(!pendingPictures.isEmpty()) {
                log.warn("文档中存在{}张图片未能绑定到任何分片，已丢弃：{}", pendingPictures.size(), pendingPictures);
            }
            return result;
        }, true);
    }

    private void bindPicture(ChunkResult target, String picture) {
        List<String> bindPictures = target.getBindPictures();
        if(bindPictures == null) {
            bindPictures = new ArrayList<>();
            target.setBindPictures(bindPictures);
        }
        bindPictures.add(picture);
    }

    private String sectionPath(Deque<int[]> titleStack, List<String> titles) {
        if(titles.isEmpty()) {
            return DEFAULT_SECTION_PATH;
        }
        // titleStack 栈顶为最深层标题，需反转为由浅到深拼接
        List<int[]> ordered = new ArrayList<>(titleStack);
        Collections.reverse(ordered);
        return ordered.stream()
                .map(item -> titles.get(item[1]))
                .reduce((a, b) -> a + ">" + b)
                .orElse("");
    }
}
