package com.airhockey.block;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;

/** Contenu de l'onglet créatif du mod. L'onglet lui-même est créé par chaque loader. */
public final class CreativeTab {
    private CreativeTab() {}

    /** Pour chaque skin, ces blocs dans l'ordre. Avec trois blocs, les rangées de neuf cases tombent juste. */
    public static List<ItemStack> items(Block... blocks) {
        List<ItemStack> items = new ArrayList<>();
        for (TableSkin skin : TableSkin.values()) {
            for (Block block : blocks) {
                ItemStack stack = new ItemStack(block);
                skin.writeTo(stack, block.getName());
                items.add(stack);
            }
        }
        return items;
    }
}
