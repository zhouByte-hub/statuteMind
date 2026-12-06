package com.zhoubyte.docling.model;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.databind.JsonNode;
import lombok.Data;

/**
 * docling JSON 中 {"$ref": "#/texts/0"} 形式的节点引用，
 * 同时兼容直接内联的节点对象（此时取其 self_ref 作为引用）
 */
@Data
public class ItemRef {

    public static final String REF_FIELD = "$ref";

    private String ref;

    public ItemRef() {
    }

    public ItemRef(String ref) {
        this.ref = ref;
    }

    @JsonCreator(mode = JsonCreator.Mode.DELEGATING)
    public static ItemRef from(JsonNode node) {
        if (node == null || node.isNull()) {
            return null;
        }
        if (node.has(REF_FIELD)) {
            return new ItemRef(node.get(REF_FIELD).asText());
        }
        if (node.has("self_ref")) {
            return new ItemRef(node.get("self_ref").asText());
        }
        return new ItemRef();
    }
}
