package com.zhoubyte.chunk.execute;

import com.zhoubyte.block.Block;
import com.zhoubyte.block.BlockType;
import com.zhoubyte.chunk.ChunkResult;
import com.zhoubyte.common.SemanticSplitterFunction;
import com.zhoubyte.config.ChunkProperties;
import com.zhoubyte.utils.FlushPackedUtils;
import io.micrometer.common.util.StringUtils;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.LinkedList;
import java.util.List;

@Component("basicContentChunkExecute")
@Slf4j
@RequiredArgsConstructor
public class BasicContentChunkExecute implements ChunkExecute{

    private final SemanticSplitterFunction semanticSplitterFunction;

    @Override
    public List<ChunkResult> blockToChunk(Block block, String sectionPath, ChunkProperties properties) {
        String text = block.getText();
        if(StringUtils.isEmpty(text)) {
            return List.of();
        }
        List<ChunkResult> result = new LinkedList<>();
        for (String splitPart : this.splitText(text, properties.getOverlap(), properties.getChunkSize(), properties.getSemantic())) {
            result.add(new ChunkResult(splitPart, BlockType.TEXT.name(), sectionPath, null, null));
        }
        return result;
    }

    @Override
    public boolean support(String content) {
        try{
            return BlockType.valueOf(content) == BlockType.TEXT;
        }catch (Exception e) {
            log.error("BasicContentChunkExecute.support 方法解析失败", e);
            return false;
        }
    }

    private List<String> splitText(String text, int overlap, int chunkSize, boolean semantic) {
        List<String> splitResult = new LinkedList<>();
        if(text.length() <= chunkSize) {
            splitResult.add(text);
            return splitResult;
        }
        if(semantic) {
            return semanticSplitterFunction.semanticSplitSentence(text);
        }
        StringBuilder packedSentence = new StringBuilder();
        for (String sentence : text.split("\n")) {
            if(StringUtils.isEmpty(sentence)) {
                continue;
            }
            if(sentence.length() > chunkSize) {
                FlushPackedUtils.flushBuffer(packedSentence, splitResult, chunkSize, overlap);
                // 退化到单个句子
                splitResult.addAll(this.splitSentenceByBoundary(sentence, chunkSize, overlap));
                continue;
            }            
            if(packedSentence.length() + sentence.length() + 1 > chunkSize) {
                FlushPackedUtils.flushBuffer(packedSentence, splitResult, chunkSize, overlap);
            }
            if(!packedSentence.isEmpty()) {
                packedSentence.append("\n");
            }
            packedSentence.append(sentence);
        }
        FlushPackedUtils.flushBuffer(packedSentence, splitResult, chunkSize, overlap);
        return splitResult;
    }

    private List<String> splitSentenceByBoundary(String text, int chunkSize, int overlap) {
        List<String> sentenceBoundary = semanticSplitterFunction.splitBySentenceBoundary(text);
        if(sentenceBoundary.isEmpty()) {
            return List.of();
        }
        List<String> result = new LinkedList<>();
        StringBuilder buffer = new StringBuilder();
        for (String sentence : sentenceBoundary) {
            if(sentence.length() > chunkSize) {
                FlushPackedUtils.flushBuffer(buffer, result, chunkSize, overlap);
                // 字符滑动窗口切分，保证全覆盖且不产生尾部碎片
                FlushPackedUtils.slidingWindow(sentence, chunkSize, overlap, result);
                continue;
            }
            if(buffer.length() + sentence.length() > chunkSize) {
                FlushPackedUtils.flushBuffer(buffer, result, chunkSize, overlap);
            }
            buffer.append(sentence);
        }
        FlushPackedUtils.flushBuffer(buffer, result, chunkSize, overlap);
        return result;
    }





}
