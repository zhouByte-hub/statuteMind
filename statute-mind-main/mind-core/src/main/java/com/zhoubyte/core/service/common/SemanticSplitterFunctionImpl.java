package com.zhoubyte.core.service.common;

import com.zhoubyte.common.SemanticSplitterFunction;
import com.zhoubyte.config.ChunkProperties;
import com.zhoubyte.utils.FlushPackedUtils;
import io.micrometer.common.util.StringUtils;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedList;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;

// 【语义分块】按 embedding 相似度决定切分点
@Service
@Slf4j
public class SemanticSplitterFunctionImpl implements SemanticSplitterFunction {

    private final static Pattern SENTENCE_BOUNDARY = Pattern.compile("(?<=[。！？；!?;])");

    private final EmbeddingModel embeddingModel;
    private final ChunkProperties chunkProperties;

    public SemanticSplitterFunctionImpl(EmbeddingModel embeddingModel, ChunkProperties chunkProperties) {
        this.chunkProperties = chunkProperties;
        this.embeddingModel = embeddingModel;
    }

    @Override
    public List<String> semanticSplitSentence(String text) {
        if(StringUtils.isEmpty(text)) {
            return List.of();
        }
        List<String> sentences = this.splitBySentenceBoundary(text);
        if(sentences.isEmpty()) {
            return List.of();
        }
        List<List<String>> sentenceGroups = sentences.size() > chunkProperties.getMinSentenceCount()
                ? groupSentenceByCutpoint(sentences, semanticCutPoints(sentences))
                : List.of(sentences);
        List<String> units = new LinkedList<>();
        for (List<String> sentenceGroup : sentenceGroups) {
            String groupJoinText = String.join("", sentenceGroup);
            // 组内的元素也同样超过大小，则退化为组内元素
            if(groupJoinText.length() > chunkProperties.getChunkSize()) {
                units.addAll(sentenceGroup);
                continue;
            }
            units.add(groupJoinText);
        }
        // 打包组内元素
        List<String> result = new LinkedList<>();
        StringBuilder packed = new StringBuilder();
        int chunkSize = chunkProperties.getChunkSize();
        for (String unit : units) {
            if(unit.length() > chunkSize) {
                FlushPackedUtils.flushBuffer(packed, result, chunkSize, chunkProperties.getOverlap());
                // 滑动窗口切分
                FlushPackedUtils.slidingWindow(unit, chunkSize, chunkProperties.getOverlap(), result);
                continue;
            }
            if(packed.length() + unit.length() > chunkSize) {
                FlushPackedUtils.flushBuffer(packed, result, chunkSize, chunkProperties.getOverlap());
            }
            packed.append(unit);
        }
        FlushPackedUtils.flushBuffer(packed, result, chunkProperties.getChunkSize(), chunkProperties.getOverlap());
        return result;
    }

    @Override
    public List<String> splitBySentenceBoundary(String text) {
        return Arrays.stream(SENTENCE_BOUNDARY.split(text)).filter(StringUtils::isNotEmpty)
                .map(String::strip).toList();
    }

    // 计算语义切分点
    private List<Integer> semanticCutPoints(List<String> sentences) {
        List<float[]> embedVectors = new LinkedList<>();
        // 将句子分批向量化
        for(int i = 0; i < sentences.size(); i+= chunkProperties.getBatchEmbeddingCount()) {
            List<float[]> embed = embeddingModel.embed(sentences.subList(i, Math.min(sentences.size(), i + chunkProperties.getBatchEmbeddingCount())));
            embedVectors.addAll(embed);
        }
        // 计算句子间的相似度
        List<Double> similarities = new ArrayList<>();
        for(int i = 0; i + 1 < embedVectors.size(); i++) {
            similarities.add(this.cosine(embedVectors.get(i), embedVectors.get(i + 1)));
        }
        // 计算平均值
        double average = similarities.stream().mapToDouble(Double::doubleValue).average().orElse(1.0);
        // 计算标准差
        double std = Math.sqrt(similarities.stream().mapToDouble(s -> Math.pow(s - average, 2)).average().orElse(0));
        // 获取容错范围
        double threshold = Math.max(average - chunkProperties.getSemanticDropFactor() * std, chunkProperties.getSemanticMinSimilarity());

        List<Integer> cutPoints = new LinkedList<>();
        for(int i = 0; i < similarities.size(); i++) {
            // 统计切分点
            if(similarities.get(i) < threshold) cutPoints.add(i);
        }
        return cutPoints;
    }

    private List<List<String>> groupSentenceByCutpoint(List<String> sentence, List<Integer> cutpoint) {
        if(sentence == null || sentence.isEmpty()) {
            return List.of();
        }
        List<List<String>> groups = new LinkedList<>();
        List<String> temp = new LinkedList<>();
        Set<Integer> cutpointSet = new HashSet<>(cutpoint);
        for(int i = 0; i < sentence.size(); i++) {
            temp.add(sentence.get(i));
            if(cutpointSet.contains(i) && i < sentence.size() - 1) {
                groups.add(temp);
                temp = new LinkedList<>();
            }
        }
        if(!temp.isEmpty()) {
            groups.add(temp);
        }
        return groups;
    }

    // 计算两个向量的余弦相似度
    private double cosine(float[] a, float[] b) {
        double dot = 0;
        double normA = 0;
        double normB = 0;
        for (int i = 0; i < a.length && i < b.length; i++) {
            dot += a[i] * b[i];
            normA += a[i] * a[i];
            normB += b[i] * b[i];
        }
        if (normA == 0 || normB == 0) {
            return 1.0;
        }
        return dot / (Math.sqrt(normA) * Math.sqrt(normB));
    }

}
