# Complex Markdown Test Sample for Docling

> 目的：测试 Docling 对 Markdown 解析、结构化输出、转为 JSON 的鲁棒性
>
> Author: Test Engineer　|　Date: 2026-12-06

---

## 1. 标题层级测试

### 1.1 三级标题

#### 1.1.1 四级标题

##### 1.1.1.1 五级标题

###### 1.1.1.1.1 六级标题

普通段落文本，包含**粗体**、*斜体*、***粗斜体***、`行内代码`、~~删除线~~、<u>下划线</u>。
这里有行内公式：$E = mc^2$，还有普通转义字符：\* \_ \` \{ \}。

## 2. 公式测试

块级独立公式：

$$
\int_{0}^{\pi} \sin(x) dx = 2
$$

矩阵示例：

$$
A =
\begin{bmatrix}
1 & 2 & 3 \\
4 & 5 & 6 \\
7 & 8 & 9
\end{bmatrix}
$$

分段函数：

$$
f(x)=
\begin{cases}
x^2 & x \ge 0 \\
-x & x < 0
\end{cases}
$$

## 3. 表格测试（重点）

### 3.1 基础对齐表

| ID | Name | Price | Status |
|---:| :--- | :----: | :----- |
| 1 | Product A | 128.50 | ✅ 正常 |
| 2 | Product B | 99.00 | ⚠️ 预警 |
| 3 | Product C | 256.75 | ❌ 失效 |

### 3.2 多行单元格 + 复杂内容表

| 模块 | 功能说明 | 备注 |
| ---- | ---- | ---- |
| Parser | 解析文档，支持 docx / xlsx / pdf | 支持公式 $y = ax + b$ |
| Converter | 输出结构化 JSON | 支持嵌套列表：<br>- 类型识别<br>- 位置框 |
| Export | 导出 md / html | 可配置保留图片引用 |

> Markdown 原生不支持单元格合并，这里用换行 `<br>` 模拟跨行复杂内容，用来测试 Docling 是否正确切分单元格文本。

## 4. 图片与链接

普通图片：

![示例图片](https://picsum.photos/id/10/500/250)

带标题引用图片：

![图表：月度营收趋势](https://picsum.photos/id/20/500/250 "营收趋势图")

超链接：

- 内部锚点：[跳转到代码块章节](#5-代码块测试)
- 外部链接：[Docling GitHub](https://github.com/docling-project/docling)

## 5. 代码块测试

### 5.1 Python 代码

```python
import pandas as pd

def calc_sum(data: list[float]) -> float:
    """求和函数，用于测试代码块解析"""
    return sum(data)

if __name__ == "__main__":
    arr = [1.1, 2.2, 3.3]
    print(calc_sum(arr))
```

### 5.2 Java 代码

```java
public class Test {
    public static void main(String[] args) {
        System.out.println("Docling markdown test");
    }
}
```

### 5.3 JSON 代码块

```json
{
  "type": "table",
  "rows": 3,
  "columns": 4,
  "has_formula": true
}
```

### 5.4 无语言标记纯文本块

```
plain text block
line one
line two
line three
```

## 6. 列表嵌套 + 任务列表

- 一级项目
  - 二级嵌套
    - 三级嵌套 A
    - 三级嵌套 B

      段落依附在列表项内部测试
  - 二级项目 2
- 一级项目 2

任务列表：

- [x] 已完成：准备 docx 测试文件
- [x] 已完成：准备 xlsx 测试文件
- [ ] 待完成：验证 markdown -> json 输出
- [ ] 待完成：校验公式、图片、表格位置

有序列表：

1. 第一步：加载文档
2. 第二步：运行解析器
   1. 子步骤 2.1：提取布局
   2. 子步骤 2.2：识别公式
3. 第三步：输出结构化结果

## 7. 引用块、脚注、定义列表

> 一级引用
>
>> 嵌套二级引用，包含 `inline code` 和公式：$a^2+b^2=c^2$

脚注测试：这里有一个需要注释的点[^note1]，还有第二个注释[^note2]。

定义列表：

Term 1
: 定义内容第一条，描述测试场景

Term 2
: 定义内容第二条，描述边界 case

[^note1]: 脚注 1：Docling 的 Markdown 输入不是它原生优先支持的源格式，重点看它会不会把 md 本身当成普通文本。
[^note2]: 脚注 2：注意区分 Markdown 源码 和 Docling 从 PDF/DOCX 转出来的 Markdown。

## 8. 混合 HTML 标签（干扰项）

<p align="center">
  <b>居中加粗文本，HTML 混排测试</b>
</p>

<br>

<span style="color:red;">红色文字（样式标签，很多解析器会丢弃样式）</span>

## 9. 分隔线与边界 case

---

另一条分割线

---

- 空段落：

（上面一行是空行，测试空节点是否生成）

- 连续特殊符号：`====` `----` `****`

## 10. 收尾汇总表

| 测试项 | 预期行为 | 风险点 |
| ---- | ---- | ---- |
| Heading | 识别层级 1~6 | 不要全部当成普通段落 |
| Table | 保留行列、单元格多行文本 | 不要自动拍平复杂单元格 |
| Formula | 保留 LaTeX 字符串 | 不要把公式拆成普通文字 |
| Code Block | 保留原始文本、语言标记 | 不要把代码当成普通段落 |
| Image | 保留 alt、url、title | 不要丢失图片元信息 |
| Footnote | 关联正文引用与脚注内容 | 容易断开引用关系 |
| List | 保留嵌套层级 | 扁平化是常见 bug |
| Task list | 区分 checked / unchecked | 复选框状态丢失 |

---

### 附：Docling 转 JSON 建议观测点

1. 标题层级是否正确映射，有没有丢失层级
2. 表格：多行单元格 `<br>` 会不会被保留或者正确拆分
3. LaTeX 公式：块公式、行内公式有没有被识别、内容是否完整（不要乱码）
4. 图片：`alt`、`src`、`title` 是否保留
5. 代码块：语言标识（python / java / json）是否存在，缩进是否保留
6. 嵌套列表、任务复选框状态是否正确
7. 脚注：引用标记与脚注内容是否关联
8. HTML 混合标签怎么处理（保留 / 过滤）
9. 空段落、分割线会不会生成多余节点

> （注：部分内容由豆包 AI 生成）