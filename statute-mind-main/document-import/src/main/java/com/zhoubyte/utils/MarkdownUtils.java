package com.zhoubyte.utils;

import java.util.LinkedList;
import java.util.List;

public class MarkdownUtils {

    // 将标题和rows拼接成一个Markdown格式的表格
    public static String toMarkdown(List<String> title, List<List<String>> rows) {
        StringBuilder builder = new StringBuilder();
        builder.append("| ");
        builder.append(String.join(" | ", escapeAll(title)));
        builder.append(" |\n");
        // 标准分隔行 | --- | --- |，保证表格可被渲染且 splitTable 能识别
        int columns = Math.max(title.size(), 1);
        builder.append("|");
        for (int i = 0; i < columns; i++) {
            builder.append(" --- |");
        }
        builder.append("\n");
        for (List<String> row : rows) {
            builder.append("| ");
            builder.append(String.join(" | ", escapeAll(row)));
            builder.append(" |\n");
        }
        return builder.toString().stripTrailing();
    }

    private static List<String> escapeAll(List<String> cells) {
        return cells.stream().map(c -> c == null ? "" : c.replace("|", "\\|").replace("\n", " ")).toList();
    }

    // 将markdown表格进行拆分
    public static List<String> splitTable(String markdown, int maxChars) {
        List<String> lines = markdown.lines().map(String::trim).toList();
        List<String> result = new LinkedList<>();
        if(lines.size() < 3 || !isTableRow(lines.getFirst()) || !isSeparatorRow(lines.get(1))) {
            return result;
        }
        String title = lines.getFirst(), separator = lines.get(1);
        StringBuilder builder = new StringBuilder(title).append("\n").append(separator);
        int length = builder.length();
        int rowCount = 0;
        for(int rowIndex = 2; rowIndex < lines.size(); rowIndex++) {
            String row = lines.get(rowIndex);
            if(!isTableRow(row)) {
                continue;
            }
            if(length + row.length() + 1 > maxChars) {
                // 先落盘已有行（仅剩表头时不产生空分片）
                if(rowCount > 0) {
                    result.add(builder.toString());
                    builder = new StringBuilder(title).append("\n").append(separator);
                    length = builder.length();
                    rowCount = 0;
                }
                // 单行超长时硬切分行，每个分片都携带表头
                if(length + row.length() + 1 > maxChars) {
                    int rowBudget = Math.max(maxChars - length - 1, 1);
                    for(int start = 0; start < row.length(); start += rowBudget) {
                        String append = title + "\n"
                                + separator + "\n"
                                + row.substring(start, Math.min(row.length(), start + rowBudget));
                        result.add(append);
                    }
                    continue;
                }
            }
            builder.append("\n").append(row);
            length += row.length() + 1;
            rowCount++;
        }
        if(rowCount > 0) {
            result.add(builder.toString());
        }
        return result;
    }

    private static boolean isTableRow(String line) {
        return line.startsWith("|") && line.endsWith("|") && line.length() >= 2;
    }

    // 判断是否是Markdown的分割行 | --- | :---: | --- |
    private static boolean isSeparatorRow(String line) {
        return isTableRow(line)
                && line.replace("|", "").replace("-", "").replace(":", "").replace(" ", "").isEmpty();
    }
}
