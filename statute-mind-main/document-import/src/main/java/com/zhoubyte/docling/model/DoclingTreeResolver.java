package com.zhoubyte.docling.model;

import io.micrometer.common.util.StringUtils;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 将 docling JSON 中的 {"$ref": "#/texts/0"} 引用还原为真实节点，
 * 并从 body 树根按 DFS 展开出阅读顺序。
 */
public class DoclingTreeResolver {

    @Data
    @AllArgsConstructor
    @NoArgsConstructor
    public static class ResolvedDocument {

        /**
         * 按阅读顺序展开的节点列表（不含 body 根自身）
         */
        private List<DocItem> readingOrder;

        /**
         * self_ref 到节点的注册表，供局部引用查找（如 inline 合并）
         */
        private Map<String, DocItem> registry;

    }

    public ResolvedDocument resolve(DoclingDocument document) {
        Map<String, DocItem> registry = new HashMap<>();
        register(registry, document.getTexts());
        register(registry, document.getTables());
        register(registry, document.getPictures());
        register(registry, document.getGroups());
        register(registry, document.getKeyValueItems());
        register(registry, document.getFormItems());
        DocItem body = document.getBody();
        if (body != null && StringUtils.isNotEmpty(body.getSelfRef())) {
            registry.put(body.getSelfRef(), body);
        }

        List<DocItem> readingOrder = new ArrayList<>();
        Set<String> visited = new HashSet<>();
        if (body != null && body.getChildren() != null && !body.getChildren().isEmpty()) {
            for (ItemRef childRef : body.getChildren()) {
                visit(childRef, registry, visited, readingOrder);
            }
        }
        // 兜底：未被树引用到的节点按池顺序追加，避免内容丢失
        appendOrphans(document, registry, visited, readingOrder);
        return new ResolvedDocument(readingOrder, registry);
    }

    private void visit(ItemRef childRef, Map<String, DocItem> registry, Set<String> visited, List<DocItem> readingOrder) {
        if (childRef == null || StringUtils.isEmpty(childRef.getRef())) {
            return;
        }
        DocItem child = registry.get(childRef.getRef());
        if (child == null || StringUtils.isEmpty(child.getSelfRef()) || !visited.add(child.getSelfRef())) {
            return;
        }
        readingOrder.add(child);
        if (child.getChildren() != null) {
            for (ItemRef grandChildRef : child.getChildren()) {
                visit(grandChildRef, registry, visited, readingOrder);
            }
        }
    }

    private void appendOrphans(DoclingDocument document, Map<String, DocItem> registry,
                               Set<String> visited, List<DocItem> readingOrder) {
        List<List<? extends DocItem>> pools = List.of(
                emptySafe(document.getTexts()), emptySafe(document.getTables()), emptySafe(document.getPictures()),
                emptySafe(document.getGroups()), emptySafe(document.getKeyValueItems()), emptySafe(document.getFormItems()));
        for (List<? extends DocItem> pool : pools) {
            for (DocItem item : pool) {
                if (item.getSelfRef() != null && !visited.contains(item.getSelfRef())) {
                    visit(new ItemRef(item.getSelfRef()), registry, visited, readingOrder);
                }
            }
        }
    }

    private void register(Map<String, DocItem> registry, List<? extends DocItem> items) {
        if (items == null) {
            return;
        }
        for (DocItem item : items) {
            if (StringUtils.isNotEmpty(item.getSelfRef())) {
                registry.putIfAbsent(item.getSelfRef(), item);
            }
        }
    }

    private <T extends DocItem> List<T> emptySafe(List<T> list) {
        return list == null ? List.of() : list;
    }
}
