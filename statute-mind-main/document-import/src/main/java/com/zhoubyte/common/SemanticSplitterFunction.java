package com.zhoubyte.common;

import java.util.List;

// 【语义分块】按 embedding 相似度决定切分点
public interface SemanticSplitterFunction {

    List<String> semanticSplitSentence(String text);

    List<String> splitBySentenceBoundary(String text);
}
