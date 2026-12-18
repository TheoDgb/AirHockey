package com.airhockey.block;

import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.BlockItemStateProperties;
import org.jspecify.annotations.Nullable;

/**
 * Apparence d'une table. Les textures sont dans textures/block/&lt;nom&gt; ; ici, l'objet qui
 * l'applique et les couleurs de ce qui bouge (palet, mallets).
 */
public enum TableSkin implements StringRepresentable {
    CLASSIC("classic", "minecraft:iron_block", false, 0xFFE0352F, 0xFFA81F1B, 0xFF2F7DE0, 0xFF1B55A8, 0xFF15181C, 0xFF3C434B),
    NEON("neon", "minecraft:glowstone_dust", true, 0xFFFF3C6E, 0xFFB81E48, 0xFF28D7FF, 0xFF1285B4, 0xFFBEFF3C, 0xFFEBFFAA),
    TAVERN("tavern", "minecraft:oak_planks", false, 0xFFBA3028, 0xFF7E1E18, 0xFF2C5CAA, 0xFF1B3C74, 0xFF281C14, 0xFF60462E),
    NETHER("nether", "minecraft:nether_brick", false, 0xFFFF4A30, 0xFFA82A18, 0xFF40D6CD, 0xFF238A86, 0xFFFFC846, 0xFFFFF0AA),
    CHERRY("cherry", "minecraft:cherry_planks", false, 0xFFD63C54, 0xFF962538, 0xFF547CD6, 0xFF355296, 0xFF462432, 0xFF8C5064),
    END("end", "minecraft:end_stone", false, 0xFFCE3846, 0xFF8C222E, 0xFF4660D2, 0xFF2C3E92, 0xFF241438, 0xFF8246AA);

    private final String name;
    private final String itemId;
    /** Palet et mallets visibles dans le noir. */
    public final boolean glows;
    public final int red, redKnob, blue, blueKnob, puckEdge, puckTop;

    TableSkin(String name, String itemId, boolean glows, int red, int redKnob, int blue, int blueKnob, int puckEdge, int puckTop) {
        this.name = name;
        this.itemId = itemId;
        this.glows = glows;
        this.red = red;
        this.redKnob = redKnob;
        this.blue = blue;
        this.blueKnob = blueKnob;
        this.puckEdge = puckEdge;
        this.puckTop = puckTop;
    }

    /** Skin appliqué par cet objet, ou null. */
    public static @Nullable TableSkin fromItem(ItemStack stack) {
        if (stack.isEmpty()) return null;
        String id = BuiltInRegistries.ITEM.getKey(stack.getItem()).toString();
        for (TableSkin skin : values()) {
            if (skin.itemId.equals(id)) return skin;
        }
        return null;
    }

    /** La pose relit ce composant toute seule. Le skin classique n'écrit rien, pour que les objets s'empilent. */
    void writeTo(ItemStack stack, Component blockName) {
        if (this == CLASSIC) return;
        stack.set(DataComponents.BLOCK_STATE, BlockItemStateProperties.EMPTY.with(AirHockeyTableBlock.SKIN, this));
        stack.set(DataComponents.ITEM_NAME, Component.translatable("airhockey.skinned", blockName, displayName()));
    }

    public Component displayName() {
        return Component.translatable("airhockey.skin." + name);
    }

    @Override
    public String getSerializedName() {
        return name;
    }
}
