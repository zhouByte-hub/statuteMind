package com.zhoubyte.parser;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.zhoubyte.block.Block;
import com.zhoubyte.block.BlockType;
import com.zhoubyte.block.ParsedDocument;
import com.zhoubyte.config.ImportProperties;
import com.zhoubyte.context.parseContext.DocumentParseContext;
import com.zhoubyte.docling.model.DocItem;
import com.zhoubyte.docling.model.DoclingDocument;
import com.zhoubyte.docling.model.DoclingTreeResolver;
import com.zhoubyte.docling.model.GroupItem;
import com.zhoubyte.docling.model.ItemRef;
import com.zhoubyte.docling.model.PictureItem;
import com.zhoubyte.docling.model.TableItem;
import com.zhoubyte.docling.model.TextItem;
import com.zhoubyte.utils.MarkdownUtils;
import io.micrometer.common.util.StringUtils;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedList;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Docling 统一解析器：将 docling 输出的 DoclingDocument JSON
 * （word/pdf/excel/markdown 四类文档共用同一 schema）转换为 {@link Block} 列表。
 */
@Component("doclingAnalyseStructureParser")
@Slf4j
public class DoclingAnalyseStructureParser implements DocumentParser {

    private static final String NOTES_LAYER = "notes";
    private static final String BASE64_MARKER = "base64,";
    private final ObjectMapper objectMapper = new ObjectMapper();

    // 支持 @Value 绑定 YAML 列表（scorpio.import.support 为列表形式），须走 ConfigurationProperties
    private final ImportProperties importProperties;

    public DoclingAnalyseStructureParser(ImportProperties importProperties) {
        this.importProperties = importProperties;
    }

    @Override
    public boolean support(String extension) {
        List<String> supportExtensionList = importProperties.getSupport();
        if(supportExtensionList == null || supportExtensionList.isEmpty()) {
            return false;
        }
        return supportExtensionList.contains(extension);
    }

    @Override
    public ParsedDocument parse(String content, String filename, DocumentParseContext context) {
        return context.executeStep(filename, "Docling解析器解析文档", parseStep -> {
            DoclingDocument document;
            try {
                document = objectMapper.readValue(content, DoclingDocument.class);
            } catch (Exception e) {
                throw new RuntimeException("Docling JSON 解析失败: " + filename, e);
            }
            DoclingTreeResolver.ResolvedDocument resolved = new DoclingTreeResolver().resolve(document);
            List<Block> blocks = new LinkedList<>();
            Set<String> emitted = new HashSet<>();
            for (DocItem item : resolved.getReadingOrder()) {
                // inline 组合并产出时其子节点已标记，避免重复输出
                if (item.getSelfRef() != null && !emitted.add(item.getSelfRef())) {
                    continue;
                }
                convert(item, resolved.getRegistry(), emitted, blocks, filename);
            }
            String title = blocks.stream()
                    .filter(block -> BlockType.TITLE == block.getType())
                    .map(Block::getText)
                    .findFirst().orElse(filename);
            return new ParsedDocument(title, filename, blocks);
        }, true);
    }

    private void convert(DocItem item, Map<String, DocItem> registry, Set<String> emitted,
                         List<Block> blocks, String filename) {
        // prov 缺失时页码兜底为 0
        Integer page = item.pageNo() == null ? 0 : item.pageNo();
        switch (item) {
            case TextItem text -> convertText(text, page, blocks, filename);
            case TableItem table -> {
                String markdown = tableToMarkdown(table);
                if (!markdown.isEmpty()) {
                    blocks.add(Block.table(markdown, page, filename));
                }
            }
            case PictureItem picture -> {
                String base64 = extractBase64(picture);
                if (base64 != null) {
                    blocks.add(Block.image(base64, page, filename));
                }
            }
            case GroupItem group -> convertGroup(group, page, registry, emitted, blocks, filename);
            default -> log.info("无匹配项");
        }
    }

    private void convertText(TextItem item, Integer page, List<Block> blocks, String filename) {
        String text = item.getText();
        if (StringUtils.isEmpty(text)) {
            return;
        }
        String label = item.getLabel() == null ? "text" : item.getLabel();
        switch (label) {
            case "title" -> blocks.add(Block.title(text, 1, page, filename));
            case "section_header" ->
                    blocks.add(Block.title(text, item.getLevel() == null ? 2 : item.getLevel(), page, filename));
            case "page_header", "page_footer" -> {
                // 页眉页脚不参与正文分块
            }
            case "list_item" -> blocks.add(Block.text(listItemText(item), page, filename));
            case "formula" -> blocks.add(Block.text("$$" + text + "$$", page, filename));
            case "code" -> blocks.add(Block.text(
                    "```" + (item.getCodeLanguage() == null ? "" : item.getCodeLanguage()) + "\n" + text + "\n```",
                    page, filename));
            default -> blocks.add(Block.text(plainText(item), page, filename));
        }
    }

    private String plainText(TextItem item) {
        // Excel 批注等 notes 层内容以批注前缀保留
        return NOTES_LAYER.equals(item.getContentLayer()) ? "[批注] " + item.getText() : item.getText();
    }

    private String listItemText(TextItem item) {
        return StringUtils.isNotEmpty(item.getMarker())
                ? item.getMarker() + " " + item.getText()
                : "- " + item.getText();
    }

    private void convertGroup(GroupItem group, Integer page, Map<String, DocItem> registry, Set<String> emitted,
                              List<Block> blocks, String filename) {
        String label = group.getLabel() == null ? "" : group.getLabel();
        switch (label) {
            // Excel sheet 名作为一级标题，保证分块时每个 sheet 独立成段
            case "sheet" -> {
                if (StringUtils.isNotEmpty(group.getName())) {
                    blocks.add(Block.title(group.getName(), 1, page, filename));
                }
            }
            // inline 组合子节点为同一段落的文本片段，合并为一个文本块
            case "inline" -> mergeInline(group, page, registry, emitted, blocks, filename);
            default -> {
                // section/list/comment_section 等容器仅组织层级，不产出块
            }
        }
    }

    private void mergeInline(GroupItem group, Integer page, Map<String, DocItem> registry, Set<String> emitted,
                             List<Block> blocks, String filename) {
        if (group.getChildren() == null || group.getChildren().isEmpty()) {
            return;
        }
        StringBuilder inline = new StringBuilder();
        for (ItemRef childRef : group.getChildren()) {
            if (childRef == null || StringUtils.isEmpty(childRef.getRef())) {
                continue;
            }
            if (registry.get(childRef.getRef()) instanceof TextItem child) {
                emitted.add(childRef.getRef());
                if (StringUtils.isNotEmpty(child.getText())) {
                    inline.append(child.getText());
                }
            }
        }
        if (!inline.isEmpty()) {
            blocks.add(Block.text(inline.toString(), page, filename));
        }
    }

    private String tableToMarkdown(TableItem table) {
        TableItem.TableData data = table.getData();
        if (data == null || data.getTableCells() == null || data.getTableCells().isEmpty()) {
            return "";
        }
        int rows = data.getNumRows() == null ? 0 : data.getNumRows();
        int cols = data.getNumCols() == null ? 0 : data.getNumCols();
        for (TableItem.TableCell cell : data.getTableCells()) {
            rows = Math.max(rows, cell.getEndRowOffsetIdx());
            cols = Math.max(cols, cell.getEndColOffsetIdx());
        }
        if (rows == 0 || cols == 0) {
            return "";
        }
        String[][] grid = new String[rows][cols];
        for (String[] row : grid) {
            Arrays.fill(row, "");
        }
        for (TableItem.TableCell cell : data.getTableCells()) {
            // markdown 不支持合并单元格，值复制填充到覆盖的每个格子
            String value = cell.getText() == null ? "" : cell.getText();
            for (int r = clamp(cell.getStartRowOffsetIdx(), rows); r < clamp(cell.getEndRowOffsetIdx(), rows); r++) {
                for (int c = clamp(cell.getStartColOffsetIdx(), cols); c < clamp(cell.getEndColOffsetIdx(), cols); c++) {
                    grid[r][c] = value;
                }
            }
        }
        List<String> header = Arrays.asList(grid[0]);
        List<List<String>> body = new ArrayList<>(rows - 1);
        for (int r = 1; r < rows; r++) {
            body.add(Arrays.asList(grid[r]));
        }
        return MarkdownUtils.toMarkdown(header, body);
    }

    private int clamp(int index, int max) {
        return Math.clamp(index, 0, max);
    }

    private String extractBase64(PictureItem picture) {
        PictureItem.ImageData image = picture.getImage();
        if (image == null || StringUtils.isEmpty(image.getUri())) {
            // 无内嵌数据的图片占位（如 PDF 位置型图片）按约定跳过
            return null;
        }
        String uri = image.getUri();
        if (!uri.startsWith("data:")) {
            return null;
        }
        int marker = uri.indexOf(BASE64_MARKER);
        return marker >= 0 ? uri.substring(marker + BASE64_MARKER.length()) : null;
    }
}
