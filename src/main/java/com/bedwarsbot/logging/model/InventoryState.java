package com.bedwarsbot.logging.model;

import java.util.Collections;
import java.util.List;

/**
 * Represents the player's inventory snapshot for a single tick.
 */
public class InventoryState {
    public final List<ItemSlot> hotbar;
    public final List<ItemSlot> armor;
    public final ItemSlot heldItem;
    public final int selectedHotbarSlot;
    public final ResourceSummary resources;

    public InventoryState(List<ItemSlot> hotbar,
                          List<ItemSlot> armor,
                          ItemSlot heldItem,
                          int selectedHotbarSlot,
                          ResourceSummary resources) {
        this.hotbar = hotbar == null ? Collections.emptyList() : hotbar;
        this.armor = armor == null ? Collections.emptyList() : armor;
        this.heldItem = heldItem;
        this.selectedHotbarSlot = selectedHotbarSlot;
        this.resources = resources == null ? ResourceSummary.EMPTY : resources;
    }

    public static class ItemSlot {
        public final int slot;
        public final String itemId;
        public final String displayName;
        public final int count;
        public final int damage;

        public ItemSlot(int slot, String itemId, String displayName, int count, int damage) {
            this.slot = slot;
            this.itemId = itemId;
            this.displayName = displayName;
            this.count = count;
            this.damage = damage;
        }
    }

    public static class ResourceSummary {
        public static final ResourceSummary EMPTY = new ResourceSummary(0, 0, 0, 0);

        public final int iron;
        public final int gold;
        public final int diamond;
        public final int emerald;

        public ResourceSummary(int iron, int gold, int diamond, int emerald) {
            this.iron = iron;
            this.gold = gold;
            this.diamond = diamond;
            this.emerald = emerald;
        }
    }
}
