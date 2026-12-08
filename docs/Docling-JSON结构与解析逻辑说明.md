# Docling JSON 结构与 DoclingAnalyseStructureParser 解析逻辑说明

> 目标读者：需要阅读/修改 `document-import/src/main/java/com/zhoubyte/parser/DoclingAnalyseStructureParser.java` 的开发者。
>
> 目标：把「Docling 输出的 JSON 长什么样」和「解析器为什么这么写」讲清楚，让你能独立改动这段代码。
>
> 本文所有结论都来自仓库内的真实样本，可随时对照验证：
>
> | 样本 | 路径 |
> | --- | --- |
> | Word 解析结果 | `docs/docling/result/wordTojson.json` |
> | PDF 解析结果 | `docs/docling/result/pdfToJson.json` |
> | Excel 解析结果 | `docs/docling/result/excelTojson.json` |
> | Markdown 解析结果 | `docs/docling/result/mdToJson.json` |
> | 原始文件 | `docs/docling/sample/` |
> | 调试入口 | `document-import/src/test/java/com/zhoubyte/docling/DoclingTest.java` |

---

## 目录

1. [数据从哪来：调用链](#1-数据从哪来调用链)
2. [Docling JSON 全景](#2-docling-json-全景)
3. [关键概念：content_layer / label / prov](#3-关键概念content_layer--label--prov)
4. [四种文档后端的差异（最重要的一张表）](#4-四种文档后端的差异最重要的一张表)
5. [解析总流程：parse() 做了什么](#5-解析总流程parse-做了什么)
6. [节点转换规则（convert 家族）](#6-节点转换规则convert-家族)
7. [三道过滤的精确语义](#7-三道过滤的精确语义)
8. [用真实样本走一遍](#8-用真实样本走一遍)
9. [为什么要这么做：设计意图总结](#9-为什么要这么做设计意图总结)
10. [已知边界与风险](#10-已知边界与风险)
11. [方法速查表](#11-方法速查表)
12. [如何调试与验证](#12-如何调试与验证)

---

## 1. 数据从哪来：调用链

```
用户上传文件
  └─ ImportTaskStreamConsumer.executeParse()
       ├─ DoclingRestClient.doPostRequest()        // 把文件 base64 发给 docling 服务
       ├─ response.getDocument().getJsonContent()  // docling 返回的 DoclingDocument（嵌套对象）
       ├─ objectMapper.writeValueAsString(...)      // 序列化成 JSON 字符串
       └─ ParserRouter.parse(documentJson, filename, ctx)
            └─ DoclingAnalyseStructureParser.parse(content, filename, ctx)
                 └─ List<Block>  →  ParsedDocument
                      └─ StructureAwareChunk.chunk()  // 后续分块、向量化
```

要点：

- 解析器收到的 `content` **就是 docling 的 `DoclingDocument` JSON 字符串**（不是 markdown、不是 html）。
- docling 对 word / pdf / excel / markdown **输出同一套 schema**（`schema_name = "DoclingDocument"`, `version = "1.12.0"`），所以一个解析器可以处理四种格式。差异只体现在「树怎么组织」「哪些 label 会出现」「prov 有没有」。
- 解析器的产物是 `List<Block>`（`TITLE / TEXT / TABLE / IMAGE`），**不是最终分片**。分片由 `StructureAwareChunk` + `BasicContentChunkExecute` / `TableChunkExecute` 完成。理解这一点，才能理解解析器里很多「为什么要 flush」「为什么要拆块」的决策。

---

## 2. Docling JSON 全景

### 2.1 顶层字段

```json
{
  "schema_name": "DoclingDocument",
  "version": "1.12.0",
  "name": "Docling复杂版面解析测试样本 ",
  "origin": { "filename": "...docx", "mimetype": "...", "binary_hash": 0, "uri": "" },
  "furniture": { "self_ref": "#/furniture", "children": [], "content_layer": "furniture", "label": "unspecified", "name": "_root_" },
  "body":      { "self_ref": "#/body", "children": [ {"$ref": "#/texts/0"}, ... ], "content_layer": "body", "label": "unspecified", "name": "_root_" },
  "groups":   [ ... ],
  "texts":    [ ... ],
  "tables":   [ ... ],
  "pictures": [ ... ],
  "key_value_items": [],
  "form_items": [],
  "pages": { "1": { "size": { "width": 595.3, "height": 841.9 }, "page_no": 1 } }
}
```

| 字段 | 含义 | 解析器是否使用 |
| --- | --- | --- |
| `schema_name` / `version` | schema 标识与版本 | 否 |
| `name` / `origin` | 文档名与来源信息 | 否（标题取自第一个 TITLE 块） |
| `body` | **正文树根**，阅读顺序的唯一来源 | 是（`DoclingTreeResolver` 从这里 DFS） |
| `furniture` | 页眉页脚等装饰性内容树根 | **否**（不注册、不遍历；见 §7.2） |
| `texts` | 文本节点池 | 是 |
| `tables` | 表格节点池 | 是 |
| `pictures` | 图片节点池 | 是 |
| `groups` | 分组节点池（sheet / list / inline / 富文本单元格分组等） | 是 |
| `key_value_items` / `form_items` | 表单/键值对节点池 | 仅注册，不产出块（`convert` 走 default 分支） |
| `pages` | 页尺寸与页码（key 为页码字符串） | 否（页码取自节点自身的 `prov`） |

### 2.2 核心组织方式：**扁平池 + 引用树**

这是理解整个解析器最关键的一点。Docling 的 JSON 是「**双份数据**」：

1. **扁平池**：所有节点实体平铺在 `texts[] / tables[] / pictures[] / groups[]` 里，每个节点有唯一 `self_ref`，形如 `#/texts/0`、`#/tables/1`、`#/groups/5`。
2. **引用树**：节点之间**只通过 `{"$ref": "#/texts/0"}` 互相引用**，用 `parent` / `children` 表达层级。树根是 `body`。

真实片段（Word 样本，`#/texts/0` 是文档标题）：

```json
{
  "self_ref": "#/texts/0",
  "parent": { "$ref": "#/body" },
  "children": [
    { "$ref": "#/texts/1" }, { "$ref": "#/texts/2" }, { "$ref": "#/tables/0" },
    { "$ref": "#/texts/3" }, { "$ref": "#/texts/15" }, { "$ref": "#/texts/43" },
    { "$ref": "#/texts/75" }, { "$ref": "#/texts/103" }, { "$ref": "#/texts/111" }, { "$ref": "#/texts/126" }
  ],
  "content_layer": "body",
  "label": "title",
  "prov": [],
  "orig": "Docling 复杂版面解析测试样本",
  "text": "Docling 复杂版面解析测试样本"
}
```

**为什么解析器不直接按数组顺序遍历？**
因为数组顺序 ≠ 阅读顺序。docling 会按「标题层级」把后续内容挂成子树（Word/Markdown），或按「页内版面顺序」平铺（PDF）。只有从 `body` 做 DFS 才能拿到正确的阅读顺序。这就是 `DoclingTreeResolver` 存在的唯一理由。

**为什么又需要池？**
因为 `children` 里只有引用（`$ref`），必须先建立 `self_ref → 节点对象` 的注册表才能解引用。`DoclingTreeResolver.resolve()` 就是干这件事：

```java
registry:  Map<String, DocItem>   // "#/texts/0" -> TextItem 对象
readingOrder: List<DocItem>       // 从 body DFS 展开的节点列表（不含 body 自身）
```

实现细节（`DoclingTreeResolver`）：

- 注册顺序：`texts → tables → pictures → groups → key_value_items → form_items → body`，用 `putIfAbsent`（先到先得）。
- **`furniture` 根不注册**，所以任何指向 `#/furniture` 的引用都解不到（会 `MISSING`）。样本里 `furniture.children` 本来就是空的，属于「双保险」。
- DFS 用 `visited` 集合按 `self_ref` 去重，防止同一节点被引用两次而重复输出。
- **孤儿兜底** `appendOrphans()`：遍历所有池，把没被树引用到的节点按池顺序追加到末尾。目的是「宁可顺序不完美，也不丢内容」。

### 2.3 引用的两种形态：`ItemRef`

`ItemRef` 用 `@JsonCreator(DELEGATING)` 同时兼容两种写法（见 `ItemRef.from(JsonNode)`）：

```json
{ "$ref": "#/texts/0" }          // 正常情况：纯引用
{ "self_ref": "#/texts/0", ... } // 内联节点对象：退化为取 self_ref
```

所以解析器里所有「拿引用」的代码都长这样：

```java
String ref = childRef.getRef();          // 可能是 null/空
DocItem child = registry.get(ref);       // 可能为 null
if (child == null) { continue; }
```

这三行「防御」不是多余的，而是因为 docling 不同后端/版本对同一语义的表达不一致。

### 2.4 节点公共字段（`DocItem`）

| 字段 | 类型 | 说明 |
| --- | --- | --- |
| `self_ref` | String | 节点唯一引用路径，如 `#/texts/0` |
| `parent` | ItemRef | 父节点引用 |
| `children` | List\<ItemRef\> | 子节点引用（**可能为 null / 空数组**） |
| `content_layer` | String | 内容层级：`body` / `furniture` / `notes` / `invisible` |
| `label` | String | 语义标签，见 §3.2 |
| `prov` | List\<ProvItem\> | 版面溯源：`page_no`、`bbox{l,t,r,b,coord_origin}`、`charspan` |
| `captions` | List\<ItemRef\> | 表题/图题引用（**只有部分节点有**） |
| `references` / `footnotes` | List\<ItemRef\> | 交叉引用/脚注（当前解析器未使用） |

`DocItem.pageNo()`：取 `prov` 中第一个非空 `page_no`；`prov` 为 null 或空数组时返回 `null`。

### 2.5 四类节点子类字段

**TextItem**（`texts[]`）

| 字段 | 说明 | 解析器用途 |
| --- | --- | --- |
| `text` | 节点文本（公式为 LaTeX） | 主内容 |
| `orig` | 原始文本（可能含换行/连字符） | 未使用 |
| `formatting` | `{bold, italic, underline, strikethrough, script}` | 未使用（格式被丢弃，只保留 `script` 语义无关） |
| `level` | `section_header` 的级别（1 起） | 生成 TITLE 块的 level |
| `enumerated` | `list_item` 是否有序 | 未使用（靠 `marker`） |
| `marker` | 列表序号，如 `"1."`；无序列表为 `""` | 生成列表前缀 |
| `code_language` | 代码语言，可能为 `"unknown"` | 生成 ``` 围栏 |
| `hyperlink` | 链接 URL（链接文本在 `text` 里） | 还原 `[文本](URL)` |

**TableItem**（`tables[]`）

| 字段 | 说明 |
| --- | --- |
| `data.table_cells[]` | 单元格数组（见 §2.6） |
| `data.num_rows` / `num_cols` | 行列数 |
| `data.grid` | 二维单元格数组（**解析器不用**，只用 `table_cells`） |
| `data.orientation` | 如 `"rot_0"`（未使用） |
| `captions` | 表题引用（PDF 有，Word/Excel/Markdown 的表没有） |
| `children` | Word：富文本单元格分组；PDF：表题节点 |

**PictureItem**（`pictures[]`）

| 字段 | 说明 |
| --- | --- |
| `image` | `{mimetype, dpi, size{width,height}, uri}`，**可能整体缺失** |
| `image.uri` | 形如 `data:image/png;base64,iVBOR...` 的 data URI |
| `meta` | 扩展元数据，如 `classification.predictions`、`tabular_chart.chart_data`（**解析器未使用**） |
| `captions` | 图题引用 |
| `children` | PDF/Markdown：图片区域内识别出的文字节点（图内标签） |

**GroupItem**（`groups[]`）

| 字段 | 说明 |
| --- | --- |
| `name` | 分组名。取值非常杂：`sheet 名`、`"group"`、`"list"`、`"ordered list"`、`"page header"`、`"page footer"`、`"comment-01-明细数据-B5"`、`rich_cell_group_2_0_0` |
| `label` | `sheet` / `list` / `inline` / `section` / `comment_section` / `unspecified` |

### 2.6 表格 `data` 结构（合并单元格靠偏移量表达）

```json
"data": {
  "num_rows": 12, "num_cols": 5,
  "table_cells": [
    { "row_span": 2, "col_span": 1,
      "start_row_offset_idx": 0, "end_row_offset_idx": 2,
      "start_col_offset_idx": 0, "end_col_offset_idx": 1,
      "text": "解析维度",
      "column_header": true, "row_header": false, "row_section": false, "fillable": false,
      "bbox": { "l": 75.24, "t": 478.9, "r": 96.2, "b": 488.6, "coord_origin": "TOPLEFT" },
      "ref": { "$ref": "#/groups/9" }          // 仅 Word 富文本单元格有
    }
  ]
}
```

约定：`[start_row_offset_idx, end_row_offset_idx)` 是**左闭右开**的行列区间；`row_span/col_span` 与区间一致（冗余）。合并单元格就是区间大于 1。

**Excel 的坑**：空单元格不会出现在 `table_cells` 里。例如 `excelTojson.json` 的 `#/tables/0`：`num_rows=2, num_cols=6`，但只有 2 个 cell（都是 `col_span=6` 的整行合并）。所以**不能**用 `table_cells.size()` 推断行列数，必须靠 `num_rows/num_cols` 与 `end_*_offset_idx` 的最大值。

---

## 3. 关键概念：content_layer / label / prov

### 3.1 `content_layer`：决定「这段内容要不要进正文」

样本中实际出现的取值：

| 取值 | 含义 | 出现位置 | 解析器处理 |
| --- | --- | --- | --- |
| `body` | 正文 | 绝大多数节点 | 正常转换 |
| `furniture` | 页眉/页脚等装饰内容 | Word：`page header`/`page footer` 分组及其子文本；PDF：`label=page_header/page_footer` 的文本 | **整棵子树丢弃**（`isFurniture`） |
| `notes` | 批注 | Excel：`comment_section` 分组及其子文本 | **独立成块 + 加 `[批注] ` 前缀** |
| `invisible` | 隐藏内容 | Excel 隐藏工作表（`#/groups/9` `06-隐藏页` 及其下 2 张表） | **未特殊处理，会被当作正文输出**（见 §10） |

真实片段（Excel 批注）：

```json
{ "self_ref": "#/groups/2", "parent": { "$ref": "#/body" }, "children": [ { "$ref": "#/texts/0" } ],
  "content_layer": "notes", "name": "comment-01-明细数据-B5", "label": "comment_section" }

{ "self_ref": "#/texts/0", "parent": { "$ref": "#/groups/2" }, "children": [],
  "content_layer": "notes", "label": "text", "prov": [],
  "orig": "[author:  ]: 客户名称含中英文混排与“有限公司”等后缀。",
  "text": "[author:  ]: 客户名称含中英文混排与“有限公司”等后缀。" }
```

### 3.2 `label`：决定「这段内容变成什么块」

样本中实际出现的全部 label：

| label | 所属池 | 语义 | 解析器行为 |
| --- | --- | --- | --- |
| `title` | texts | 文档标题 | `Block.title(level=1)`，强制 flush |
| `section_header` | texts | 章节标题 | `Block.title(level=item.level ?: 2)`，强制 flush |
| `text` | texts | 普通段落 | 进聚合缓冲 |
| `list_item` | texts | 列表项 | 进聚合缓冲，加 `marker` 或 `- ` 前缀 |
| `formula` | texts | 公式（LaTeX） | 独立成块 `$$...$$`，强制 flush |
| `code` | texts | 代码块 | 独立成块 ```` ```lang ... ``` ````，强制 flush |
| `caption` | texts | 表题/图题 | 走 default → 进聚合缓冲；若是表的 caption 则被表格吸收 |
| `page_header` / `page_footer` | texts | 页眉页脚（PDF） | 丢弃（`log.debug`） |
| `table` | tables | 表格 | `Block.table(markdown)`，强制 flush |
| `picture` | pictures | 图片 | `Block.image(dataURI)`，强制 flush；无 image 则跳过 |
| `sheet` | groups | Excel 工作表 | `Block.title(sheetName, level=1)`，强制 flush |
| `list` | groups | 列表容器 | 递归合并为带缩进的多行文本 |
| `inline` | groups | 同一段落内的文本片段组 | 拼接成一个段落文本 |
| `section` | groups | 容器（Word 页眉页脚分组就是它） | 不产出块 |
| `comment_section` | groups | Excel 批注容器 | 不产出块（子文本按 notes 处理） |
| `unspecified` | groups / body / furniture | 未分类容器 | 不产出块 |

### 3.3 `prov` 与页码

| 后端 | `prov` | 结果页码 |
| --- | --- | --- |
| PDF | 有真实 `page_no` + `bbox`（`coord_origin=BOTTOMLEFT`） | 真实页码 |
| Excel | 有 `page_no`（**一个 sheet 一页**，如 8 个 sheet → pages 1..8），`bbox` 是格子坐标 | 真实「页」 |
| Word | `"prov": []` 空数组 | `null` → 兜底 **0** |
| Markdown | `"prov": []` 空数组 | `null` → 兜底 **0** |

代码里对应 `convert()` 开头那句注释：

```java
// prov 缺失时页码兜底为 0：word/markdown 后端不产出 prov，页码仅对 pdf/excel 有效
Integer page = item.pageNo() == null ? 0 : item.pageNo();
```

`prov` 里的 `bbox` / `charspan` 目前完全没用（保留在模型里）。

---

## 4. 四种文档后端的差异（最重要的一张表）

同一套 schema，四种后端「树形」和「标签」差别很大。**改代码前先看这张表**，否则很容易把只在某一种后端成立的假设写进通用逻辑。

| 维度 | Word (docx) | PDF | Excel (xlsx) | Markdown |
| --- | --- | --- | --- | --- |
| 树形 | **按标题层级嵌套**：`body → title → section_header → …` | **完全扁平**：所有节点 `parent=#/body`，`body.children` 有 95 个 | **按 sheet 分组**：`body → sheet group → tables/texts/pictures` | **按标题层级嵌套**（同 Word） |
| `prov` | 空数组 | 有（真实页码+坐标） | 有（一 sheet 一页） | 空数组 |
| 页眉页脚 | `label=section` 的 group（`name="page header"`），`content_layer=furniture`，挂在 `body` 下 | `label=page_header/page_footer` 的 text，`content_layer=furniture`，直接挂 `body` | 无 | 无 |
| 表格内容 | 单元格文本**在 `table_cells` 里有一份**，同时在 `rich_cell_group_*` 分组下**又有一份**文本节点 | 只有 `table_cells`；表格 `children` 是表题 | 只有 `table_cells`（空单元格缺失） | 只有 `table_cells` |
| 表题 | 无 `captions`（「表1　…」是普通 text 节点） | 表有 `captions` 引用，且表题节点是表的 child | 表无 `captions` | 表无 `captions` |
| 图题 | 无 | 图片有 `captions`，图题是图片的 child | 图片有 `captions`（图表），图题是 sheet 的 child | 图片有 `captions`，图题是图片的 child |
| 图片数据 | 有 `image.uri`（base64 data URI） | **无 `image` 字段**，但图片有大量子文本（图内文字） | 部分有 `image`，部分只有 `meta`（含 `tabular_chart.chart_data`） | 无 `image` |
| 公式 | `label=formula`，`text` 是 LaTeX；独立公式 = `inline` 组（公式 + 编号） | `label=formula` 但 **`text` 为空**（内容在 `orig`） | 无 | 公式以 `label=text` + 原始 `$$...$$` 文本出现 |
| 列表 | `list` group → `list_item`；子列表挂在 `list_item` 下 | `list` group → `list_item`（扁平，无子列表） | 无 | `list` group（`name="list"` / `"ordered list"`）→ `list_item`，子列表挂在 `list_item` 下 |
| 特有结构 | `rich_cell_group_*`、字符级 `inline` 组 | 图片子文本、页眉页脚穿插在正文流里 | `sheet` 分组、`comment_section`（notes）、`invisible` 隐藏页 | `inline` 组内可含 `code` 节点；任务列表/引用块被拍平成 text |

---

## 5. 解析总流程：parse() 做了什么

```java
public ParsedDocument parse(String content, String filename, DocumentParseContext context) {
  return context.executeStep(filename, "Docling解析器解析文档", step -> {
    // ① 反序列化
    DoclingDocument document = objectMapper.readValue(content, DoclingDocument.class);

    // ② 解引用 + 展开阅读顺序
    DoclingTreeResolver.ResolvedDocument resolved = new DoclingTreeResolver().resolve(document);
    Map<String, DocItem> registry = resolved.getRegistry();

    // ③ 预建「表格 self_ref → 单元格文本列表」索引（用于判重）
    Map<String, List<String>> tableCellTexts = indexTableCellTexts(document);

    // ④ 主循环：按阅读顺序逐节点过「四道关卡」再转换
    List<Block> blocks = new LinkedList<>();
    Set<String> emitted = new HashSet<>();
    TextAggregator aggregator = new TextAggregator(blocks, filename, aggregateSize());
    for (DocItem item : resolved.getReadingOrder()) {
      if (item.getSelfRef() != null && !emitted.add(item.getSelfRef())) continue; // 关卡1：已输出过
      if (isFurniture(item, registry)) continue;                                  // 关卡2：页眉页脚
      if (isTableCellContent(item, registry, tableCellTexts)) continue;           // 关卡3：表格单元格重复副本
      convert(item, registry, emitted, aggregator, blocks, filename);             // 关卡4：分派转换
    }

    // ⑤ 收尾：把缓冲里剩余文本落块，取第一个 TITLE 作为文档标题
    aggregator.flush();
    String title = blocks.stream().filter(b -> BlockType.TITLE == b.getType())
                    .map(Block::getText).findFirst().orElse(filename);
    return new ParsedDocument(title, filename, blocks);
  }, true);
}
```

### 5.1 为什么需要 `emitted` 集合？

因为**一个节点可能以两种身份出现在阅读顺序里**：

- `inline` 组 / `list` 组在合并时会把子节点「吃掉」（子节点内容已经拼进父节点产出的文本里）；
- 表格的 `captions` 引用的表题节点，**同时也是表格的 child**，会出现在 DFS 阅读顺序中。

如果不记账，就会出现「同一段文字输出两次」。`emitted` 就是这份账：`Set<self_ref>`，主循环用 `!emitted.add(ref)` 做「首次见到才处理」，合并类方法（`mergeInline` / `collectListLines` / `collectSubLists` / `captionText`）负责把被吃掉的子节点登记进去。

注意 `item.getSelfRef() != null` 的判断：极个别节点可能没有 `self_ref`，此时跳过查重直接处理。

### 5.2 为什么需要 `indexTableCellTexts` 预建索引？

Word 后端会把单元格内容**存两份**：一份在 `data.table_cells[].text`，一份作为独立的文本节点挂在 `rich_cell_group_*` 分组下。这两份内容完全一样，如果都输出，表格内容会先以 markdown 表格出现一次，再以零散段落出现一次 —— 对检索来说是**严重污染**（重复 + 语义碎片）。

预建索引是为了在主循环中 O(1) 拿到「某张表的所有单元格文本」，用于判断某个文本节点是不是单元格内容的重复副本（详见 §7.3）。

### 5.3 `TextAggregator`：段落聚合缓冲

```java
public void append(String text, Integer page) {
    if (StringUtils.isEmpty(text)) return;
    if (!pending.isEmpty() && pending.length() + text.length() + 1 > target) flush();  // 超长先落块
    if (!pending.isEmpty()) pending.append("\n");                                      // 段落间用换行分隔
    pending.append(text);
    if (this.page == null) this.page = page;                                           // 页码取第一段
}

public void flush() {
    if (pending.isEmpty()) return;
    blocks.add(Block.text(pending.toString(), page == null ? 0 : page, filename));
    pending.setLength(0); page = null;
}
```

- `target` = `chunkProperties.chunkSize`（默认 500；`aggregateSize()` 对 null/≤0 兜底 500）。
- **为什么要聚合？** docling 一个段落就是一个节点，直接一节点一块会产生大量几十字的碎片块，embedding 语义不足、召回率低。聚合到接近 `chunkSize` 再落块，正好让下游 `BasicContentChunkExecute` 少做二次切分。
- **为什么 `flush()` 必须在标题/表格/图片前调用？** 两个原因：
  1. **保序**：`Block` 列表是有序的，缓冲里的文本必须先落块，才能保证「文本 → 标题 → 文本」的顺序不被打乱。
  2. **保 sectionPath**：`StructureAwareChunk` 是按「遇到 TITLE 就更新标题栈」的顺序给后续块打 `sectionPath` 的。如果一个文本块跨越了标题边界，这段文本会被归到**错误的章节**下，检索时上下文就错了。

### 5.4 输出

`ParsedDocument(title, filename, blocks)`。`title` 取第一个 `TITLE` 块文本；文档没有标题时退化为文件名。

---

## 6. 节点转换规则（convert 家族）

### 6.1 分派：`convert()`

```java
Integer page = item.pageNo() == null ? 0 : item.pageNo();
switch (item) {
  case TextItem text       -> convertText(text, page, aggregator, blocks, filename);
  case TableItem table     -> { flush; caption + markdown → Block.table }
  case PictureItem picture -> { flush; 有 base64 → Block.image }
  case GroupItem group     -> convertGroup(group, page, registry, emitted, aggregator, blocks, filename);
  default                  -> log.info("无匹配项");   // key_value_items / form_items 等
}
```

用的是 Java 21 的 pattern-matching switch，所以 `key_value_items` / `form_items`（声明为 `DocItem`）会落到 `default`，只打日志、不产出块。

### 6.2 文本：`convertText()` 的 label 分流

| label | 动作 | 为什么 |
| --- | --- | --- |
| `title` | `flush()` + `Block.title(text, 1, …)` | 文档标题固定一级；必须先 flush 保住顺序与 sectionPath |
| `section_header` | `flush()` + `Block.title(text, level ?: 2, …)` | 用 docling 给的 `level`；缺失时兜底 2，避免与文档标题同级 |
| `page_header` / `page_footer` | 丢弃（debug 日志） | 装饰内容不应进检索正文。正常情况下它们已被 `isFurniture` 拦掉，这里是**第二道防线**（防止 `content_layer` 标错） |
| `list_item` | `appendParagraph(item, listItemText(item), …)` | 列表项是段落的一部分，参与聚合 |
| `formula` | `flush()` + `Block.text("$$" + text + "$$")` | 独立公式必须独立成块，不能和相邻段落合并（合并会破坏 LaTeX 结构、也让公式脱离上下文） |
| `code` | `flush()` + `Block.text("```lang\n…\n```")` | 代码块必须保结构；`code_language` 为 `"unknown"` 时退化为无语言围栏 |
| default（`text` / `caption` / 其它） | `appendParagraph(item, plainText(item), …)` | 普通段落进缓冲 |

`text` 为空时**直接 return**（`StringUtils.isEmpty(text)`）—— 这正是 PDF 公式被丢弃的原因（见 §10）。

### 6.3 三个文本加工函数

```java
// 段落入口分流器：进缓冲 还是 独立成块
private void appendParagraph(TextItem item, String text, Integer page, TextAggregator aggregator) {
    if (NOTES_LAYER.equals(item.getContentLayer())) {
        aggregator.flush();      // 批注与正文语义不同，不与相邻段落合并
        aggregator.append(text, page);
        aggregator.flush();
        return;
    }
    aggregator.append(text, page);
}

// 批注加前缀，保留“这是批注”的语义
private String plainText(TextItem item) {
    String text = linkText(item);
    return NOTES_LAYER.equals(item.getContentLayer()) ? "[批注] " + text : text;
}

// 超链接还原成 markdown
private String linkText(TextItem item) {
    if (StringUtils.isEmpty(item.getHyperlink())) return item.getText();
    return "[" + item.getText() + "](" + item.getHyperlink() + ")";
}

// 列表项前缀
private String listItemText(TextItem item) {
    return StringUtils.isNotEmpty(item.getMarker()) ? item.getMarker() + " " + item.getText() : "- " + item.getText();
}
```

设计意图：

- **批注独立成块**：Excel 批注（`[author:  ]: 客户名称…`）语义上不属于任何段落，混进正文段落会让检索结果出现「半句正文 + 半句批注」的脏数据。所以前后都 `flush()`，让它独占一个 TEXT 块，并用 `[批注] ` 前缀保证脱离上下文也能被理解。
- **超链接保留**：docling 把「链接文字」放 `text`、「URL」放 `hyperlink`，如果只取 `text` 就丢掉了 URL。还原成 `[文本](URL)` 是 markdown 兼容写法，下游切分不会破坏它。
- **列表前缀**：`marker` 为空字符串（Word/Markdown 的无序列表就是 `""`）时用 `- ` 兜底，保证列表结构在纯文本里仍然可读。

### 6.4 `inline` 组：`mergeInline()` 与行内/独立公式判定

`inline` 组的语义是「**同一个段落被拆成了多个片段**」（Word 字符级格式、公式混排；Markdown 行内代码等）。所以必须**拼回去**，否则一个段落会变成十几个碎片块。

```java
List<TextItem> children = 收集 registry 中的 TextItem 子节点;
children.forEach(c -> emitted.add(ref));            // 记账，避免主循环重复输出

boolean displayFormula = children.stream().allMatch(this::isFormulaOrNumbering);

StringBuilder inline = new StringBuilder();
for (TextItem child : children) {
    if (child.getText() 为空) continue;
    if (FORMULA_LABEL.equals(child.getLabel())) {
        inline.append(displayFormula ? "$$" + text + "$$" : "$" + text + "$");
    } else {
        inline.append(linkText(child));
    }
}

if (displayFormula) { flush(); append(inline); flush(); }  // 独立公式：独占一块
else { append(inline); }                                  // 行内：并入段落
```

`isFormulaOrNumbering`：

```java
private static final Pattern NUMBERING_PATTERN = Pattern.compile("^[（(]?\\d+[)）]?$");

private boolean isFormulaOrNumbering(TextItem item) {
    if (FORMULA_LABEL.equals(item.getLabel())) return true;
    String text = item.getText();
    return StringUtils.isNotEmpty(text) && NUMBERING_PATTERN.matcher(text.strip()).matches();
}
```

**为什么要有这个判定？** Word 的独立公式是这种结构（真实样本 `#/groups/33`）：

```
#/groups/33  label=inline  children=[#/texts/89, #/texts/90]
  #/texts/89  label=formula  text="\int_{0}^{ \infty }e^{-x^{2}}dx=\sqrt{\frac{ \pi }{2}}"
  #/texts/90  label=text     text="　　（1）"        ← 公式编号，不是正文
```

- 如果组内**只有公式和编号**（`allMatch`）→ 判定为**独立公式**：用 `$$…$$` 包裹，并且 flush 前后，编号被一并保留在同一块里（编号是公式的一部分，不能丢）。
- 只要组里混进了普通文字（如「再给出一个恒等式：」）→ 判定为**行内公式**：用 `$…$` 包裹，整段并入聚合缓冲。

`NUMBERING_PATTERN` 匹配 `1`、`（1）`、`(2)`；`text.strip()` 用来去掉 Word 里的全角空格前缀（`\u3000` 在 Java 中 `isWhitespace` 为 true，能被 `strip()` 去掉）。这就是常量注释「独立公式的编号文本，如（1）、(2)，不视为正文」的含义。

**注意**：`mergeInline` 只处理 `TextItem` 子节点并登记 `emitted`；非 TextItem 子节点（嵌套 group）不会被登记，留给主循环处理。组内 `label=code` 的子节点走 `linkText`，即**不会**加代码围栏（Markdown 的行内代码因此退化为纯文本）。

### 6.5 `list` 组：`mergeList()` / `collectListLines()` / `collectSubLists()`

```java
private void mergeList(GroupItem group, …) {
    List<String> lines = new ArrayList<>();
    collectListLines(group, registry, emitted, lines, 0);
    if (!lines.isEmpty()) aggregator.append(String.join("\n", lines), page);
}

private void collectListLines(DocItem container, …, List<String> lines, int depth) {
    for (ItemRef childRef : container.getChildren()) {
        DocItem child = registry.get(childRef.getRef());
        if (child == null) continue;
        if (child instanceof TextItem item && LIST_ITEM_LABEL.equals(item.getLabel())) {
            emitted.add(childRef.getRef());
            if (文本非空) lines.add("  ".repeat(depth) + listItemText(item));
            collectSubLists(item, registry, emitted, lines, depth + 1);   // 子列表挂在列表项下
        } else if (child instanceof GroupItem g && LIST_LABEL.equals(g.getLabel())) {
            emitted.add(childRef.getRef());
            collectListLines(g, registry, emitted, lines, depth + 1);
        }
        // 其它节点交由主循环正常转换，避免内容丢失
    }
}
```

设计意图：

- **整棵列表合成一个文本块**，层级用 2 空格缩进表达。理由：列表项如果各自成块，会产生大量「- 表格识别：还原行列结构与合并关系；」这种脱离上下文的碎片，检索几乎无法命中。合并后一次 append 进缓冲，语义完整。
- **缩进靠 `depth`**：`depth` 由树层级决定，而不是靠 docling 的样式信息 —— 因为 docling 不给缩进量，只给父子关系。
- **`collectSubLists` 只找 `list` 分组**：子列表在 docling 里是挂在 `list_item` 下的 `list` group（真实样本 `#/texts/31 → #/groups/7`）。若列表项下挂的是 `inline` 组（Markdown 的 `#/texts/39` 就是这种），它不会被列表合并吃掉，而是留给主循环 → 后续由 `mergeInline` 输出。**这样保证不丢内容**，代价是这部分文字的输出位置会排在整棵列表之后。
- **列表项文本为空时不加行**（Markdown 里「空段落」测试用例就是这种），但仍然递归找子列表。

### 6.6 `sheet` 分组：为什么变成一级标题

```java
case "sheet" -> {
    if (StringUtils.isNotEmpty(group.getName())) {
        aggregator.flush();
        blocks.add(Block.title(group.getName(), 1, page, filename));
    }
}
```

Excel 的 `sheet` 分组是 `body` 的直接子节点，`name` 就是工作表名（如 `00-说明`、`01-明细数据`）。把它输出成 `TITLE(level=1)`，是为了让 `StructureAwareChunk` 把它压进标题栈：这样**每个 sheet 的内容都会带上 `sectionPath = "01-明细数据"`，不同 sheet 的分片不会互相污染**，检索时也能按 sheet 定位。

### 6.7 表格：`captionText()` + `tableToMarkdown()` + `joinCaption()`

```java
case TableItem table -> {
    aggregator.flush();                                   // 表格是块级元素，先落块
    String caption = captionText(table, registry, emitted);
    String markdown = tableToMarkdown(table);
    if (!markdown.isEmpty()) {
        blocks.add(Block.table(joinCaption(caption, markdown), page, filename));
    } else if (!caption.isEmpty()) {
        aggregator.append(caption, page);                  // 表格没内容时，表题退回正文
    }
}
```

**`captionText`**：遍历 `table.getCaptions()` 的引用，从 registry 取出 `TextItem`，登记 `emitted`（避免表题作为表格 child 再被主循环输出一次），用空格拼接多个表题。

> 为什么必须登记 `emitted`？PDF 样本里表题节点**既是** `table.captions` 的引用，**又是** `table.children` 的成员：
> ```json
> { "self_ref": "#/tables/1", "children": [ { "$ref": "#/texts/8" } ], "captions": [ { "$ref": "#/texts/8" } ] }
> { "self_ref": "#/texts/8", "parent": { "$ref": "#/tables/1" }, "label": "caption", "text": "表 1 样本对象构成清单" }
> ```
> DFS 会先访问 table 再访问 caption。不登记就会「表格里有一行表题，正文里又有一句表题」。

**`tableToMarkdown`**：

```java
int rows = data.getNumRows() ?: 0, cols = data.getNumCols() ?: 0;
for (cell : tableCells) {                       // 以偏移量为准，兼容 numRows/numCols 缺失或偏小
    rows = max(rows, cell.getEndRowOffsetIdx());
    cols = max(cols, cell.getEndColOffsetIdx());
}
String[][] grid = new String[rows][cols];        // 先全填 ""
for (cell : tableCells) {
    String value = cell.getText() == null ? "" : cell.getText();
    for (r = clamp(startRow, rows); r < clamp(endRow, rows); r++)
        for (c = clamp(startCol, cols); c < clamp(endCol, cols); c++)
            grid[r][c] = value;                  // 合并单元格：值复制到覆盖的每个格子
}
header = grid[0]; body = grid[1..rows-1];
return MarkdownUtils.toMarkdown(header, body);
```

设计意图：

- **用 `table_cells` 而不是 `data.grid`**：两者内容一致，但 `table_cells` 是扁平数组、带偏移量，处理合并单元格更直接；`grid` 是 docling 已经展开好的二维数组（Excel 样本里能看到合并单元格被复制成多份），用它也行，但 `table_cells` 在所有后端都稳定存在。
- **行列数以偏移量最大值为准**：Excel 会省略空单元格，`num_rows/num_cols` 也可能缺失（`null`），只有偏移量是可靠的。
- **合并单元格 → 值复制**：Markdown 表格语法**不支持** rowspan/colspan。与其丢信息，不如把值填满覆盖区域（下游 `MarkdownUtils.splitTable` 按行切分时，重复值也能保持行语义）。
- **`clamp`**：防御异常偏移量（负数或越界）导致数组越界。`Math.clamp` 需要 JDK 21+。
- **第一行永远当表头**：即使 `column_header=false`，也按 `grid[0]` 生成表头 + `| --- |` 分隔行。这是 markdown 表格的硬性要求（`MarkdownUtils.splitTable` 靠 `isSeparatorRow` 识别）。
- **`MarkdownUtils.toMarkdown`** 会把单元格里的 `|` 转义为 `\|`、把换行替换成空格（否则会破坏表格行结构）。

**`joinCaption`**：表题非空时 `caption + "\n" + markdown`，让表题和表格落在**同一个 TABLE 块**里 —— 表题是表格语义的一部分（「表 1 样本对象构成清单」+ 表格），拆开会让表格分片失去可检索的语义锚点。

### 6.8 图片：`extractBase64()`

```java
private String extractBase64(PictureItem picture) {
    PictureItem.ImageData image = picture.getImage();
    if (image == null || StringUtils.isEmpty(image.getUri())) {
        // 无内嵌数据的图片占位（如 PDF 位置型图片）按约定跳过
        return null;
    }
    return image.getUri();
}
```

- **只有内嵌了图片数据的节点才产出 IMAGE 块**。PDF 的图片是「位置型」的：只有 `prov` 坐标和一堆子文本（图内识别出的文字），没有 `image` 字段；Excel 的图表图片可能只有 `meta`（含 `classification` 与 `tabular_chart.chart_data`）。这些都被跳过。
- **注意命名**：方法叫 `extractBase64`，实际返回的是**完整 data URI**（`data:image/png;base64,iVBOR...`），不是裸 base64。`Block.image` 存的就是这个字符串。
- **图片的子文本不会被丢弃**：PDF 图片的 `children`（图内文字）不在 `emitted` 里，主循环会照常把它们当普通段落输出。所以「图片本身跳过」不等于「图片内容丢失」。
- **图片的 `captions` 未被使用**：`captionText` 只对 `TableItem` 调用。图片的图题节点通常也是图片的 child，会作为普通文本（`label=caption` 走 default）输出，不会和图片绑在一起。

---

## 7. 三道过滤的精确语义

### 7.1 `isFurniture()`：向上找 `content_layer == "furniture"`

```java
private boolean isFurniture(DocItem item, Map<String, DocItem> registry) {
    DocItem current = item;
    for (int depth = 0; current != null && depth < ANCESTOR_WALK_LIMIT; depth++) {
        if ("furniture".equals(current.getContentLayer())) return true;
        current = parentOf(current, registry);
    }
    return false;
}
```

- **从自身开始**往上走（自身可能就是 furniture 节点）。
- **为什么要向上走？** Word 的页眉页脚是「分组（furniture）+ 子文本（也是 furniture）」两层；PDF 是单层。向上走可以覆盖「祖先是 furniture 但自身 layer 标成 body」的容错场景。
- `ANCESTOR_WALK_LIMIT = 32`：防止异常数据（`parent` 成环）导致死循环。

### 7.2 `furniture` 根树为什么不会被遍历？

`DoclingTreeResolver` 只从 `body` 出发做 DFS，且只注册 `body`（不注册 `furniture`）。所以：

- `document.furniture` 这棵树**完全不会被访问**；
- 真正被过滤的，是那些**挂在 `body` 下的 furniture 节点**（Word 的 `#/groups/44` `page header`、PDF 的 `#/texts/2` `page_header`）。

也就是说 `isFurniture` 是必需的，不能假设「页眉页脚都在 furniture 树里」。

### 7.3 `isTableCellContent()`：识别表格单元格内容的重复副本

```java
private boolean isTableCellContent(DocItem item, Map<String, DocItem> registry,
                                   Map<String, List<String>> tableCellTexts) {
    boolean inRichCellGroup = false;
    // 从 parent 起步而非 item 自身，是因为 item 本身可能就是 TableItem，不能把自己判掉
    DocItem current = parentOf(item, registry);
    for (int depth = 0; current != null && depth < ANCESTOR_WALK_LIMIT; depth++) {
        if (current instanceof GroupItem group && group.getName() != null
                && group.getName().startsWith("rich_cell_group_")) {
            inRichCellGroup = true;                       // Word 富文本单元格分组
        }
        if (current instanceof TableItem table) {
            if ("caption".equals(item.getLabel())) return false;   // 表题不在 table_cells 中，需保留
            if (inRichCellGroup) return true;                      // Word：直接判重
            return isCoveredByCells(item, tableCellTexts.get(table.getSelfRef()));
        }
        current = parentOf(current, registry);
    }
    return false;
}

private boolean isCoveredByCells(DocItem item, List<String> cellTexts) {
    if (!(item instanceof TextItem text) || 文本为空 || cellTexts == null) return false;
    for (String cellText : cellTexts) {
        if (cellText != null && cellText.contains(text.getText())) return true;   // 子串包含
    }
    return false;
}
```

三层判断，逐层兜底：

| 场景 | 命中条件 | 结果 |
| --- | --- | --- |
| 表题 | `item.label == "caption"` | **保留**（表题不在 `table_cells` 里，若按「被单元格覆盖」判掉，表题就丢了） |
| Word 富文本单元格 | 祖先中有 `name` 以 `rich_cell_group_` 开头的 GroupItem | **丢弃**（内容与 `table_cells` 完全重复） |
| 其它挂在表下的文本 | 文本是某单元格文本的**子串** | **丢弃**（兜底判重） |
| 表格自身 / 分组自身 | `isCoveredByCells` 要求 `instanceof TextItem` | **保留**（分组走 `convertGroup` default，不产出块；表格正常转换） |

**为什么从 `parent` 起步？** 注释说得很清楚：如果从 `item` 自身起步，那么 `item` 是 `TableItem` 时会把自己当成祖先，一旦命中 `isCoveredByCells`（表格的 `text` 为空所以不会，但逻辑上很危险）就会把整张表判掉。

**`rich_cell_group_` 前缀的来源**（Word 样本真实结构）：

```
#/tables/1  (TableItem)
  ├─ data.table_cells[0] = { text: "序号", ref: { "$ref": "#/groups/0" }, … }
  └─ children: [ #/groups/0, #/groups/1, … ]
        #/groups/0  (GroupItem, label=unspecified, name="rich_cell_group_2_0_0")
          └─ #/texts/9  (TextItem, label=text, text="序号", formatting.bold=true)
```

命名规律是 `rich_cell_group_<表序号(从1开始)>_<行>_<列>`；单元格里的 `ref` 字段指向对应分组（解析器的 `TableCell` 未映射 `ref`，靠 `ignoreUnknown` 忽略）。**只有表头单元格有富文本分组**（因为只有表头带格式），所以样本里 50 个单元格只有 5 个 `ref`。

**`isCoveredByCells` 的风险**：用的是 `contains` 子串匹配。对很短的文本（如 `"1"`、`"2"`）容易误判 —— 只要某个单元格文本里包含它就会被丢弃。当前样本里这类节点都挂在 `rich_cell_group_` 下（走第二条分支），所以没暴露；一旦 docling 换了结构，风险就会显现（见 §10）。

### 7.4 `parentOf()`：统一的父节点解引用

```java
private DocItem parentOf(DocItem item, Map<String, DocItem> registry) {
    ItemRef parent = item.getParent();
    if (parent == null || StringUtils.isEmpty(parent.getRef())) return null;
    return registry.get(parent.getRef());
}
```

`parent` 缺失、引用为空、引用解不到（`MISSING`）三种情况都返回 `null`，调用方靠 `current != null` 终止循环。

---

## 8. 用真实样本走一遍

### 8.1 Word：字符级格式段落（inline 合并）

```
#/texts/16  section_header level=2 "2.1　字符级格式"
  ├─ #/groups/5  label=inline name="group"  children=[#/texts/17 … #/texts/27]
  └─ #/texts/28  label=text "段落层面还包含两端对齐…"
```

`#/groups/5` 的 11 个子节点是同一段落被格式切碎的片段（`加粗的结论性表述`、`、`、`倾斜的英文术语`、下标 `2`…）。

处理过程：

1. 主循环遇到 `#/texts/16`（section_header）→ `flush()` + `Block.title("2.1　字符级格式", level=2)`。
2. 遇到 `#/groups/5`（inline）→ `mergeInline`：
   - 11 个子节点全部登记 `emitted`；
   - `allMatch(isFormulaOrNumbering)` = false（有普通文字）→ `displayFormula = false`；
   - 依次拼接 `linkText(child)`（无 `hyperlink`，直接取 `text`）→ 得到一整段；
   - `aggregator.append(整段文本)`。
3. 遇到 `#/texts/28` → default → `append`。
4. 后续遇到标题/表格时 `flush()`，把这段文本落成一个 TEXT 块。

**如果不做 inline 合并**，这段话会变成 11 个几十字的碎片块，检索「下标形式的水分子式」这类查询基本不可能命中。

### 8.2 Word：表格 + 富文本单元格判重

```
#/texts/7   section_header "1.2　样本对象构成"
  ├─ #/texts/8   label=text "表1　样本对象构成清单"     ← Word 没有 captions，只是普通段落
  ├─ #/tables/1  label=table  children=[#/groups/0 … #/groups/4]
  │    └─ #/groups/0  name="rich_cell_group_2_0_0"
  │         └─ #/texts/9  label=text "序号"   ← 与 table_cells[0].text 重复
  └─ #/texts/14  label=text "表 1 之外，第 6 章还布置了…"
```

处理过程：

1. `#/texts/8` → 进缓冲（「表1　样本对象构成清单」作为正文段落保留，因为 Word 不给 `captions`）。
2. `#/tables/1` → `flush()` → `captionText` 返回 `""`（`captions` 为空）→ `tableToMarkdown` 生成 10×5 表格 → `Block.table(markdown)`。
3. `#/groups/0`（rich_cell_group，label=unspecified）→ `isTableCellContent`：从 parent（table）起步，`inRichCellGroup=false`，命中 `TableItem` → `isCoveredByCells(GroupItem)` → 非 TextItem → `false` → 不丢弃 → `convertGroup` → label 未匹配 → **不产出块**。
4. `#/texts/9`（"序号"）→ `isTableCellContent`：祖先含 `rich_cell_group_2_0_0` → `inRichCellGroup=true` → 命中 `TableItem` → **返回 true，丢弃**。
5. `#/texts/14` → 进缓冲。

结果：表头文字只出现在 markdown 表格里，不会再以零散段落重复出现。

### 8.3 PDF：表题被表格吸收

```
#/tables/1  label=table  children=[#/texts/8]  captions=[{#/texts/8}]
  #/texts/8  label=caption  text="表 1 样本对象构成清单"
```

1. `#/tables/1` → `flush()` → `captionText` 取到 `#/texts/8`，**登记 `emitted`** → `joinCaption("表 1 样本对象构成清单", markdown)` → 一个 TABLE 块。
2. DFS 接着访问 `#/texts/8` → `emitted.add` 失败 → **跳过**（不会重复输出）。

若不登记 `emitted`，表题会在正文里再出现一次。

### 8.4 Excel：sheet 变标题 + 批注独立成块

```
#/body
  ├─ #/groups/0  label=sheet name="00-说明" children=[#/tables/0..3]
  ├─ #/groups/1  label=sheet name="01-明细数据" children=[#/tables/4]
  ├─ #/groups/2  label=comment_section content_layer=notes children=[#/texts/0]
  │    └─ #/texts/0  label=text content_layer=notes text="[author:  ]: 客户名称含中英文混排…"
  ├─ …
  └─ #/groups/9  label=sheet name="06-隐藏页" content_layer=invisible children=[#/tables/15, #/tables/16]
```

1. `#/groups/0`（sheet）→ `flush()` + `Block.title("00-说明", level=1)`；其下 4 张表各自成为 TABLE 块，页码来自 `prov.page_no=1`。
2. `#/groups/2`（comment_section）→ `isFurniture` 否 → `isTableCellContent` 否 → `convertGroup` → label 未匹配 → 不产出块。
3. `#/texts/0`（notes）→ `isFurniture` 否（layer 是 notes 不是 furniture）→ `convertText` → label=`text` → default → `appendParagraph(item, plainText(item))`：
   - `plainText` 加前缀 → `"[批注] [author:  ]: 客户名称含中英文混排…"`
   - `appendParagraph` 检测到 `notes` → `flush()` → `append` → `flush()` → **独立成一个 TEXT 块**。
4. `#/groups/9`（invisible 隐藏页）→ **没有专门过滤** → 输出 `Block.title("06-隐藏页", 1)`，其下两张表也照常输出（见 §10）。

---

## 9. 为什么要这么做：设计意图总结

把散落在各处的「为什么」集中起来，就是这套解析器的设计主线：

1. **一切为了 RAG 检索质量**。解析器的产物最终要变成分片 → embedding → 检索。所以：
   - 段落要**聚合**到接近 `chunkSize`（避免碎片块语义不足）；
   - 列表要**整棵合并**（避免「- 公式识别：…」这种孤立碎片）；
   - `inline` 组要**拼回段落**（docling 按字符格式切碎是版面需要，不是语义需要）；
   - 批注、公式、代码要**独立成块**（结构不能被相邻段落污染）；
   - 表题要和表格**绑在同一块**（给表格分片提供语义锚点）；
   - 超链接要**保留 URL**（否则丢失可检索的目标信息）。

2. **宁可少输出，不可重复输出**。重复内容在检索里是「污染」：同一段文字命中两次、表格内容既以表格又以段落出现。所以有三重去重机制：
   - `emitted` 记账（组合并 / 表题吸收）；
   - `isTableCellContent`（单元格内容与 `table_cells` 重复）；
   - `visited`（`DoclingTreeResolver` DFS 层面）。

3. **宁可顺序不完美，不可丢内容**。所以：
   - `DoclingTreeResolver.appendOrphans()` 把没被树引用的节点按池顺序补到末尾；
   - `collectListLines` 遇到非列表节点时「交由主循环正常转换」；
   - 表格没内容但有表题时，表题退回正文缓冲。

4. **必须尊重 docling 的树，而不是数组**。阅读顺序只来自 `body` DFS；数组顺序不可靠（Word/Markdown 按标题嵌套，PDF 平铺，Excel 按 sheet 分组）。

5. **所有判断都要能兜底**。docling 后端差异极大（同一个语义有 4 种表达），所以代码里大量 `null` 判断、`?: 2`、`clamp`、`ANCESTOR_WALK_LIMIT`、`strip()` 这类防御。**这不是冗余，而是因为这段代码要同时吃下四种后端**。

6. **与下游分块的契约**。`StructureAwareChunk` 依赖：
   - TITLE 块出现的位置 → 决定 `sectionPath`；
   - IMAGE 块 → 绑定到**上一个**分片（`bindPictures`）；
   - TEXT / TABLE 块 → 交给各自的 `ChunkExecute`。
   
   所以解析器必须保证 **Block 顺序与文档顺序一致**（这就是到处 `flush()` 的根本原因），并且**把 sheet 名变成 TITLE**（让每个 sheet 有独立 `sectionPath`）。

---

## 10. 已知边界与风险

以下都是当前实现的真实行为，改动前请知悉：

| # | 现象 | 原因 | 影响 |
| --- | --- | --- | --- |
| 1 | **Excel 隐藏工作表内容会进入正文** | `content_layer=invisible` 未被过滤（只过滤了 `furniture`） | 隐藏页 `06-隐藏页` 及其 2 张表会变成标题+表格进入检索库 |
| 2 | **PDF 公式被丢弃** | PDF 的 `label=formula` 节点 `text` 为空串（内容在 `orig`，如 `"A = 1 2 3 4 5 6"`），`convertText` 开头 `isEmpty` 直接 return | PDF 独立公式不进正文。若要修，可考虑 `text` 为空时回退 `orig` |
| 3 | **带表题的表格超出 `maxTableChars` 时只能硬截断** | `joinCaption` 把表题放在首行，而 `MarkdownUtils.splitTable` 要求首行是表格行、次行是分隔行；表题在首行会导致解析失败 → `TableChunkExecute` 退化为 `truncateGroupWhenParseFailed` 硬切 | 大表格丢失「每片带表头」的能力，跨片语义断裂 |
| 4 | **图片的图题不与图片绑定** | `captionText` 只对 `TableItem` 调用；图片 `captions` 未使用 | 图题作为普通文本输出，和图片块分离（图片本身还可能因无 `image` 被跳过） |
| 5 | **Excel 图表数据未利用** | 图表图片只有 `meta.tabular_chart.chart_data`（结构化表格），无 `image` → `extractBase64` 返回 null | 图表的数值信息丢失 |
| 6 | **PDF 图片的图内文字会作为正文段落输出** | 图片的 `children`（图内标签）未登记 `emitted`，主循环照常转换 | 会出现「1400」「300」「(ms)」这类孤立数字段落，可能污染检索 |
| 7 | **`isCoveredByCells` 用子串匹配，短文本可能误判** | `cellText.contains(text.getText())` | 若某后端把单元格文本直接挂在 `TableItem` 下（非 `rich_cell_group_`），`"1"`、`"2"` 这类短文本可能被误删 |
| 8 | **Markdown 行内代码退化为纯文本** | `mergeInline` 对非 formula 子节点统一走 `linkText`，不加 `` ` `` | `inline code` 丢失代码标记 |
| 9 | **`code_language` 常为 `"unknown"`** | docling 未识别语言时给 `"unknown"` | 代码块围栏变成 ```` ``` ````（无语言），语义略降 |
| 10 | **`extractBase64` 名不副实** | 返回的是完整 data URI（`data:image/png;base64,...`） | 命名易误导；下游若当成裸 base64 处理会出错 |
| 11 | **列表项下的 `inline` 组输出位置会后移** | `collectListLines` / `collectSubLists` 只吃 `list` 分组，`inline` 组留给主循环 | 这部分文字会排在整棵列表之后，顺序与原文略有偏差（但不丢内容） |
| 12 | **孤儿节点顺序不可控** | `appendOrphans` 按池顺序（texts→tables→pictures→groups→kv→form）追加 | 若 docling 出现树引用缺失，内容会集中堆到文档末尾 |
| 13 | **`key_value_items` / `form_items` 不产出块** | `convert` 的 switch 落到 `default`，只 `log.info("无匹配项")` | 表单类文档（扫描件表单）会丢内容 |
| 14 | **`formatting`（加粗/斜体/上下标）全部丢弃** | 解析器只取 `text` | 上下标（如 `H₂O` 的 `2`）在 `inline` 合并后变成 `H2O`，语义基本保留但格式丢失 |
| 15 | **页码对 Word/Markdown 恒为 0** | 后端不产出 `prov` | 这两类文档无法按页码定位/引用 |
| 16 | **第一行永远被当作表头** | `tableToMarkdown` 用 `grid[0]` 作 header，忽略 `column_header` 标记 | 无表头的表格会被强行加一行表头 |

---

## 11. 方法速查表

| 方法 | 作用 | 一句话「为什么」 |
| --- | --- | --- |
| `support(extension)` | 按 `scorpio.import.support` 判断是否支持该扩展名 | 路由用；配置驱动 |
| `parse(...)` | 主流程：反序列化 → 解引用 → 四道关卡 → 转换 → 收尾 | 唯一入口 |
| `aggregateSize()` | 聚合目标长度（`chunkSize`，兜底 500） | 让解析期聚合与分块期切分对齐 |
| `convert(...)` | 按节点类型分派；统一兜底页码 | 类型分派 + 页码兜底 |
| `convertText(...)` | 按 `label` 把文本分流成标题/段落/公式/代码 | label 是 docling 唯一的语义线索 |
| `appendParagraph(...)` | 决定「进缓冲」还是「独立成块」（notes 特判） | 批注不能与正文混排 |
| `plainText(...)` | notes 层加 `[批注] ` 前缀 | 脱离上下文也能理解 |
| `linkText(...)` | 还原 `[文本](URL)` | docling 把文本和 URL 拆成两个字段 |
| `listItemText(...)` | 加 `marker` 或 `- ` 前缀 | 保留列表结构 |
| `convertGroup(...)` | 按 `label` 处理 sheet / inline / list / 其它 | 容器节点本身不产出内容 |
| `mergeInline(...)` | 把同一段落的片段拼回去；判定行内/独立公式 | 避免字符级格式把段落切碎 |
| `isFormulaOrNumbering(...)` | 判断「公式或公式编号」 | 区分独立公式（公式+编号）与行内公式 |
| `mergeList(...)` | 整棵列表合并为一个多行文本 | 避免列表项成为孤立碎片 |
| `collectListLines(...)` | 递归收集列表行，按 `depth` 缩进 | 层级用缩进表达 |
| `collectSubLists(...)` | 找挂在 `list_item` 下的子列表 | 子列表的父节点是列表项而非列表 |
| `captionText(...)` | 取表题并登记 `emitted` | 表题既是 `captions` 引用又是表格 child，会重复 |
| `joinCaption(...)` | 表题 + markdown 合成一个块 | 表题是表格语义的一部分 |
| `isFurniture(...)` | 自身及祖先含 `content_layer=furniture` 则丢弃 | 页眉页脚不进检索正文 |
| `isTableCellContent(...)` | 判断是否为单元格内容的重复副本 | Word 会把单元格文本存两份 |
| `isCoveredByCells(...)` | 文本是否为某单元格文本的子串 | 兜底判重 |
| `parentOf(...)` | 统一的父节点解引用（三种异常都返回 null） | docling 各后端字段完整度不一致 |
| `indexTableCellTexts(...)` | 预建 `表格 self_ref → 单元格文本列表` | 主循环里要 O(1) 判重 |
| `tableToMarkdown(...)` | `table_cells` → 二维网格 → markdown | Markdown 不支持合并单元格，只能值复制 |
| `clamp(index, max)` | `Math.clamp` 包装 | 防越界 |
| `extractBase64(...)` | 取 `image.uri`（data URI），无则 null | 只有内嵌图片数据的节点才产出 IMAGE |

---

## 12. 如何调试与验证

1. **准备样本**：docling 服务（`http://localhost:5001`）+ `docs/docling/sample/` 下的原始文件。
2. **生成 JSON**：`DoclingTest.testDoPostRequest()` 会把 docling 返回的 `json_content` 打印出来；或直接用 `docs/docling/result/` 里已有的四份结果。
3. **跑解析**：`DoclingTest.testDoclingParse()`（支持 `-Dsample=路径` 指定样本），会打印块总数、类型分布、TEXT 长度分布与每块内容。
4. **跑分块**：`DoclingTest.testStructureChunk()`，可以看到 `sectionPath` 与分片内容，验证「标题 → sectionPath」链路是否符合预期。
5. **观察 JSON 结构时的小技巧**：
   - 先看 `body.children` 判断树形（Word/Markdown 嵌套、PDF 扁平、Excel 按 sheet）；
   - 再看节点的 `parent` / `children` 确认层级；
   - `content_layer` 决定要不要进正文，`label` 决定变成什么块；
   - 表格先看 `data.num_rows/num_cols` 与 `table_cells.size()` 是否一致（Excel 会缺空单元格）；
   - 图片先看有没有 `image` 字段。
6. **改动后的自检清单**：
   - 是否有内容被**重复**输出（查 `emitted` / `isTableCellContent`）；
   - 是否有内容被**丢弃**（查 `isEmpty(text)`、`extractBase64` 返回 null、switch default）；
   - Block 顺序是否与原文一致（查 `flush()` 是否在标题/表格/图片前调用）；
   - `sectionPath` 是否正确（查标题 level 与 sheet → TITLE 的转换）。

---

## 附：一句话总览

> Docling 的 JSON 是「**扁平池 + `$ref` 引用树**」的双份结构；解析器先从 `body` 做 DFS 拿到阅读顺序，再用 **`emitted` 去重 + `furniture` 过滤 + 单元格判重** 三道关卡剔除噪音，然后按 `label` 把节点转成 `TITLE / TEXT / TABLE / IMAGE` 四类块，并用 `TextAggregator` 把零散段落聚合成接近 `chunkSize` 的文本块 —— 一切为了下游分片与检索的语义质量。
