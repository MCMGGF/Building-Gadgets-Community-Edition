package com.direwolf20.buildinggadgets.common.jobs;

import com.direwolf20.buildinggadgets.common.tools.UniqueItem;
import com.google.common.collect.ImmutableMap;

import java.util.Map;

public final class InventorySnapshot {
    private final ImmutableMap<UniqueItem, Integer> items;
    private final int constructionPaste;

    private InventorySnapshot(Map<UniqueItem, Integer> items, int constructionPaste) {
        this.items = ImmutableMap.copyOf(items);
        this.constructionPaste = constructionPaste;
    }

    public static InventorySnapshot copyOf(Map<UniqueItem, Integer> items, int constructionPaste) {
        return new InventorySnapshot(items, constructionPaste);
    }

    public int getCount(UniqueItem item) {
        Integer count = items.get(item);
        return count == null ? 0 : count;
    }

    public int getConstructionPaste() {
        return constructionPaste;
    }

    public ImmutableMap<UniqueItem, Integer> getItems() {
        return items;
    }
}
