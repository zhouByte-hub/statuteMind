package com.zhoubyte.utils;

import java.util.List;

public class FlushPackedUtils {

    public static void flushBuffer(StringBuilder packedSentence, List<String> splitResult, int chunkSize, int overlap) {
        if(packedSentence.isEmpty()) {
            return;
        }
        while(packedSentence.length() > chunkSize) {
            splitResult.add(packedSentence.substring(0, chunkSize));
            packedSentence.delete(0, Math.min(packedSentence.length(), chunkSize - overlap));
        }
        if(!packedSentence.isEmpty()) {
            splitResult.add(packedSentence.toString());
        }
        packedSentence.setLength(0);
    }


    public static void flushBuffer(StringBuilder cjkBuffer, List<String> tokens, Integer cjkSize) {
        if(cjkBuffer.isEmpty()) {
            return;
        }
        int length = cjkBuffer.length();
        if(length > cjkSize) {
            for(int i = 0; (i + cjkSize) <= length; i++) {
                tokens.add(cjkBuffer.substring(i, Math.min(i + cjkSize, length)));
            }
        }else {
            tokens.add(cjkBuffer.toString());
        }
        cjkBuffer.setLength(0);
    }


    public static void flushBuffer(StringBuilder wordBuffer, List<String> tokens) {
        if(wordBuffer.isEmpty()) {
            return;
        }
        tokens.add(wordBuffer.toString());
        wordBuffer.setLength(0);
    }

    /**
     * 字符滑动窗口切分：步长 = chunkSize - overlap，保证覆盖全文。
     * 末尾不足一步长时不单独成片，而是向前对齐（每片均为 chunkSize 长度）。
     */
    public static void slidingWindow(String text, int chunkSize, int overlap, List<String> result) {
        int length = text.length();
        if(length <= chunkSize) {
            result.add(text);
            return;
        }
        int step = Math.max(chunkSize - overlap, 1);
        int count = (int) Math.ceil((double) (length - chunkSize) / step) + 1;
        for(int i = 0; i < count; i++) {
            // 最后一窗从尾部对齐，避免产生过短的碎片分片
            int start = (i == count - 1) ? length - chunkSize : i * step;
            result.add(text.substring(start, start + chunkSize));
        }
    }
}
