package com.zhoubyte.block;

import io.micrometer.common.util.StringUtils;
import lombok.AllArgsConstructor;
import lombok.Data;

import java.util.List;


/**
 * 段落聚合缓冲：同一标题区间内连续文本累积到目标长度后落块，
 * 段落之间保留换行分隔，避免产生大量碎片块降低召回率。
 */
@Data
@AllArgsConstructor
public class TextAggregator {

    private final List<Block> blocks;
    private final String filename;
    private final int target;
    private final StringBuilder pending = new StringBuilder();
    private Integer page;

    public TextAggregator(List<Block> blocks, String filename, int target) {
        this.blocks = blocks;
        this.filename = filename;
        this.target = target;
    }

    public void append(String text, Integer page) {
        if (StringUtils.isEmpty(text)) {
            return;
        }
        if (!pending.isEmpty() && pending.length() + text.length() + 1 > target) {
            flush();
        }
        if (!pending.isEmpty()) {
            pending.append("\n");
        }
        pending.append(text);
        if (this.page == null) {
            this.page = page;
        }
    }

    public void flush() {
        if (pending.isEmpty()) {
            return;
        }
        blocks.add(Block.text(pending.toString(), page == null ? 0 : page, filename));
        pending.setLength(0);
        page = null;
    }
}
