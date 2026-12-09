package com.zhoubyte.parser;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.zhoubyte.block.Block;
import com.zhoubyte.block.BlockType;
import com.zhoubyte.block.ParsedDocument;
import com.zhoubyte.block.TextAggregator;
import com.zhoubyte.config.ChunkProperties;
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
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Docling 统一解析器：将 docling 输出的 DoclingDocument JSON
 * （word/pdf/excel/markdown 四类文档共用同一 schema）转换为 {@link Block} 列表。
 */
@Component("doclingAnalyseStructureParser")
@Slf4j
public class DoclingAnalyseStructureParser implements DocumentParser {

    private static final String NOTES_LAYER = "notes";
    private static final String LIST_LABEL = "list";
    private static final String FORMULA_LABEL = "formula";
    private static final String LIST_ITEM_LABEL = "list_item";
    /** 独立公式的编号文本，如（1）、(2)，不视为正文 */
    private static final Pattern NUMBERING_PATTERN = Pattern.compile("^[（(]?\\d+[)）]?$");
    private static final int ANCESTOR_WALK_LIMIT = 32;

    private final ObjectMapper objectMapper = new ObjectMapper();
    private final ImportProperties importProperties;
    private final ChunkProperties chunkProperties;

    public DoclingAnalyseStructureParser(ImportProperties importProperties, ChunkProperties chunkProperties) {
        this.importProperties = importProperties;
        this.chunkProperties = chunkProperties;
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
    public ParsedDocument parse(String content, String filename, String taskId, DocumentParseContext context) {
        return context.executeStep(taskId, filename, "Docling解析器解析文档", parseStep -> {
            DoclingDocument document;
            try {
                document = objectMapper.readValue(content, DoclingDocument.class);
            } catch (Exception e) {
                throw new RuntimeException("Docling JSON 解析失败: " + filename, e);
            }
            DoclingTreeResolver.ResolvedDocument resolved = new DoclingTreeResolver().resolve(document);
            Map<String, DocItem> registry = resolved.getRegistry();
            Map<String, List<String>> tableCellTexts = indexTableCellTexts(document);
            List<Block> blocks = new LinkedList<>();
            Set<String> emitted = new HashSet<>();
            TextAggregator aggregator = new TextAggregator(blocks, filename, aggregateSize());
            for (DocItem item : resolved.getReadingOrder()) {
                // inline/list 组合并产出时其子节点已标记，避免重复输出
                if (item.getSelfRef() != null && !emitted.add(item.getSelfRef())) {
                    continue;
                }
                // 页眉页脚等装饰性内容整棵子树不参与正文分块
                if (isFurniture(item, registry)) {
                    continue;
                }
                if (isTableCellContent(item, registry, tableCellTexts)) {
                    continue;
                }
                convert(item, registry, emitted, aggregator, blocks, filename);
            }
            aggregator.flush();
            String title = blocks.stream()
                    .filter(block -> BlockType.TITLE == block.getType())
                    .map(Block::getText)
                    .findFirst().orElse(filename);
            return new ParsedDocument(title, filename, blocks);
        }, true);
    }

    private int aggregateSize() {
        Integer chunkSize = chunkProperties == null ? null : chunkProperties.getChunkSize();
        return chunkSize == null || chunkSize <= 0 ? 500 : chunkSize;
    }

    private void convert(DocItem item, Map<String, DocItem> registry, Set<String> emitted,
                         TextAggregator aggregator, List<Block> blocks, String filename) {
        // prov 缺失时页码兜底为 0：word/markdown 后端不产出 prov，页码仅对 pdf/excel 有效
        Integer page = item.pageNo() == null ? 0 : item.pageNo();
        switch (item) {
            case TextItem text -> convertText(text, page, aggregator, blocks, filename);
            case TableItem table -> {
                aggregator.flush();
                String caption = captionText(table, registry, emitted);
                String markdown = tableToMarkdown(table);
                if (!markdown.isEmpty()) {
                    blocks.add(Block.table(joinCaption(caption, markdown), page, filename));
                } else if (!caption.isEmpty()) {
                    aggregator.append(caption, page);
                }
            }
            case PictureItem picture -> {
                aggregator.flush();
                String base64 = extractBase64(picture);
                if (base64 != null) {
                    blocks.add(Block.image(base64, page, filename));
                }
            }
            case GroupItem group -> convertGroup(group, page, registry, emitted, aggregator, blocks, filename);
            default -> log.info("无匹配项");
        }
    }

    private void convertText(TextItem item, Integer page, TextAggregator aggregator, List<Block> blocks, String filename) {
        String text = item.getText();
        if (StringUtils.isEmpty(text)) {
            return;
        }
        String label = item.getLabel() == null ? "text" : item.getLabel();
        switch (label) {
            case "title" -> {
                aggregator.flush();
                blocks.add(Block.title(text, 1, page, filename));
            }
            case "section_header" -> {
                aggregator.flush();
                blocks.add(Block.title(text, item.getLevel() == null ? 2 : item.getLevel(), page, filename));
            }
            case "page_header", "page_footer" -> {
                log.debug("页眉/页脚不参与正文分块，{}", text);
            }
            case LIST_ITEM_LABEL -> appendParagraph(item, listItemText(item), page, aggregator);
            case FORMULA_LABEL -> {
                // 独立公式不参与段落聚合
                aggregator.flush();
                blocks.add(Block.text("$$" + text + "$$", page, filename));
            }
            case "code" -> {
                aggregator.flush();
                blocks.add(Block.text(
                        "```" + (item.getCodeLanguage() == null ? "" : item.getCodeLanguage()) + "\n" + text + "\n```",
                        page, filename));
            }
            default -> appendParagraph(item, plainText(item), page, aggregator);
        }
    }

    // 段落文本的入口分流器，决定这段文本是 进聚合缓冲 还是 独立成块 。
    private void appendParagraph(TextItem item, String text, Integer page, TextAggregator aggregator) {
        if (NOTES_LAYER.equals(item.getContentLayer())) {
            // 批注与正文语义不同，独立成块，不与相邻段落合并
            aggregator.flush();
            aggregator.append(text, page);
            aggregator.flush();
            return;
        }
        aggregator.append(text, page);
    }

    private String plainText(TextItem item) {
        // Excel 批注等 notes 层内容以批注前缀保留
        String text = linkText(item);
        return NOTES_LAYER.equals(item.getContentLayer()) ? "[批注] " + text : text;
    }

    // 超链接保留。docling 把链接文本放在`text` 、URL 放在`hyperlink` 两个字段里
    private String linkText(TextItem item) {
        String text = item.getText();
        if (StringUtils.isEmpty(item.getHyperlink())) {
            return text;
        }
        return "[" + text + "](" + item.getHyperlink() + ")";
    }

    private String listItemText(TextItem item) {
        return StringUtils.isNotEmpty(item.getMarker())
                ? item.getMarker() + " " + item.getText()
                : "- " + item.getText();
    }

    private void convertGroup(GroupItem group, Integer page, Map<String, DocItem> registry, Set<String> emitted,
                              TextAggregator aggregator, List<Block> blocks, String filename) {
        String label = group.getLabel() == null ? "" : group.getLabel();
        switch (label) {
            // Excel sheet 名作为一级标题，保证分块时每个 sheet 独立成段
            case "sheet" -> {
                if (StringUtils.isNotEmpty(group.getName())) {
                    aggregator.flush();
                    blocks.add(Block.title(group.getName(), 1, page, filename));
                }
            }
            // inline 组合子节点为同一段落的文本片段，合并为一个文本块
            case "inline" -> mergeInline(group, page, registry, emitted, aggregator);
            // list 组整体合并为一个文本块，层级用缩进表达
            case LIST_LABEL -> mergeList(group, page, registry, emitted, aggregator);
            default -> {
                log.info("{}, section/comment_section 等容器仅组织层级，不产出块", label);
            }
        }
    }

    private void mergeInline(GroupItem group, Integer page, Map<String, DocItem> registry, Set<String> emitted,
                             TextAggregator aggregator) {
        if (group.getChildren() == null || group.getChildren().isEmpty()) {
            return;
        }
        List<TextItem> children = new ArrayList<>();
        for (ItemRef childRef : group.getChildren()) {
            if (childRef == null || StringUtils.isEmpty(childRef.getRef())) {
                continue;
            }
            if (registry.get(childRef.getRef()) instanceof TextItem child) {
                emitted.add(childRef.getRef());
                children.add(child);
            }
        }
        if (children.isEmpty()) {
            return;
        }
        // 组内只有公式与编号时视为独立公式，否则公式按行内公式处理
        boolean displayFormula = children.stream().allMatch(this::isFormulaOrNumbering);
        StringBuilder inline = new StringBuilder();
        for (TextItem child : children) {
            if (StringUtils.isEmpty(child.getText())) {
                continue;
            }
            if (FORMULA_LABEL.equals(child.getLabel())) {
                inline.append(displayFormula ? "$$" + child.getText() + "$$" : "$" + child.getText() + "$");
            } else {
                inline.append(linkText(child));
            }
        }
        if (inline.isEmpty()) {
            return;
        }
        if (displayFormula) {
            // 独立公式独立成块，不与相邻段落合并
            aggregator.flush();
            aggregator.append(inline.toString(), page);
            aggregator.flush();
            return;
        }
        aggregator.append(inline.toString(), page);
    }

    private boolean isFormulaOrNumbering(TextItem item) {
        if (FORMULA_LABEL.equals(item.getLabel())) {
            return true;
        }
        String text = item.getText();
        return StringUtils.isNotEmpty(text) && NUMBERING_PATTERN.matcher(text.strip()).matches();
    }

    private void mergeList(GroupItem group, Integer page, Map<String, DocItem> registry, Set<String> emitted,
                           TextAggregator aggregator) {
        List<String> lines = new ArrayList<>();
        collectListLines(group, registry, emitted, lines, 0);
        if (!lines.isEmpty()) {
            aggregator.append(String.join("\n", lines), page);
        }
    }

    private void collectListLines(DocItem container, Map<String, DocItem> registry, Set<String> emitted,
                                  List<String> lines, int depth) {
        if (container.getChildren() == null) {
            return;
        }
        for (ItemRef childRef : container.getChildren()) {
            if (childRef == null || StringUtils.isEmpty(childRef.getRef())) {
                continue;
            }
            DocItem child = registry.get(childRef.getRef());
            if (child == null) {
                continue;
            }
            if (child instanceof TextItem item && LIST_ITEM_LABEL.equals(item.getLabel())) {
                emitted.add(childRef.getRef());
                if (StringUtils.isNotEmpty(item.getText())) {
                    lines.add("  ".repeat(depth) + listItemText(item));
                }
                // 子列表挂在列表项下，层级比当前项深一级
                collectSubLists(item, registry, emitted, lines, depth + 1);
            } else if (child instanceof GroupItem group && LIST_LABEL.equals(group.getLabel())) {
                emitted.add(childRef.getRef());
                collectListLines(group, registry, emitted, lines, depth + 1);
            }
            // 其它节点交由主循环正常转换，避免内容丢失
        }
    }

    private void collectSubLists(DocItem item, Map<String, DocItem> registry, Set<String> emitted,
                                 List<String> lines, int depth) {
        if (item.getChildren() == null) {
            return;
        }
        for (ItemRef childRef : item.getChildren()) {
            if (childRef == null || StringUtils.isEmpty(childRef.getRef())) {
                continue;
            }
            if (registry.get(childRef.getRef()) instanceof GroupItem group && LIST_LABEL.equals(group.getLabel())) {
                emitted.add(childRef.getRef());
                collectListLines(group, registry, emitted, lines, depth);
            }
        }
    }

    private String captionText(TableItem table, Map<String, DocItem> registry, Set<String> emitted) {
        if (table.getCaptions() == null || table.getCaptions().isEmpty()) {
            return "";
        }
        List<String> captions = new ArrayList<>();
        for (ItemRef captionRef : table.getCaptions()) {
            if (captionRef == null || StringUtils.isEmpty(captionRef.getRef())) {
                continue;
            }
            if (registry.get(captionRef.getRef()) instanceof TextItem caption
                    && StringUtils.isNotEmpty(caption.getText())) {
                emitted.add(captionRef.getRef());
                captions.add(caption.getText());
            }
        }
        return String.join(" ", captions);
    }

    private String joinCaption(String caption, String markdown) {
        return caption.isEmpty() ? markdown : caption + "\n" + markdown;
    }

    private boolean isFurniture(DocItem item, Map<String, DocItem> registry) {
        DocItem current = item;
        for (int depth = 0; current != null && depth < ANCESTOR_WALK_LIMIT; depth++) {
            if ("furniture".equals(current.getContentLayer())) {
                return true;
            }
            current = parentOf(current, registry);
        }
        return false;
    }

    // 判断当前节点是不是 表格单元格内容的重复副本
    private boolean isTableCellContent(DocItem item, Map<String, DocItem> registry,
                                       Map<String, List<String>> tableCellTexts) {
        boolean inRichCellGroup = false;
        // 从parent起步而非item自身，是因为item本身可能就是TableItem ，不能把自己判掉；
        DocItem current = parentOf(item, registry);
        for (int depth = 0; current != null && depth < ANCESTOR_WALK_LIMIT; depth++) {
            //  Word 富文本单元格分组前缀，其子文本已存在于 table_cells 中
            if (current instanceof GroupItem group && group.getName() != null
                    && group.getName().startsWith("rich_cell_group_")) {
                inRichCellGroup = true;
            }
            if (current instanceof TableItem table) {
                // 表题不在 table_cells 中，需保留
                if ("caption".equals(item.getLabel())) {
                    return false;
                }
                if (inRichCellGroup) {
                    return true;
                }
                return isCoveredByCells(item, tableCellTexts.get(table.getSelfRef()));
            }
            current = parentOf(current, registry);
        }
        return false;
    }

    private boolean isCoveredByCells(DocItem item, List<String> cellTexts) {
        if (!(item instanceof TextItem text) || StringUtils.isEmpty(text.getText()) || cellTexts == null) {
            return false;
        }
        for (String cellText : cellTexts) {
            if (cellText != null && cellText.contains(text.getText())) {
                return true;
            }
        }
        return false;
    }

    private DocItem parentOf(DocItem item, Map<String, DocItem> registry) {
        ItemRef parent = item.getParent();
        if (parent == null || StringUtils.isEmpty(parent.getRef())) {
            return null;
        }
        return registry.get(parent.getRef());
    }

    private Map<String, List<String>> indexTableCellTexts(DoclingDocument document) {
        Map<String, List<String>> tableCellTexts = new HashMap<>();
        if (document.getTables() == null) {
            return tableCellTexts;
        }
        for (TableItem table : document.getTables()) {
            TableItem.TableData data = table.getData();
            if (data == null || data.getTableCells() == null || StringUtils.isEmpty(table.getSelfRef())) {
                continue;
            }
            List<String> texts = new ArrayList<>();
            for (TableItem.TableCell cell : data.getTableCells()) {
                if (cell != null && StringUtils.isNotEmpty(cell.getText())) {
                    texts.add(cell.getText());
                }
            }
            tableCellTexts.put(table.getSelfRef(), texts);
        }
        return tableCellTexts;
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
       return image.getUri();
    }

}
