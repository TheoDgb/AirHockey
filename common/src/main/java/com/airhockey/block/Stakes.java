package com.airhockey.block;

import com.airhockey.game.StakeSplit;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Prediction;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import org.jspecify.annotations.Nullable;

/**
 * Objets misés, gardés par la table. Un objet est toujours à un seul endroit : l'inventaire d'un joueur,
 * une mise, ou la liste « à rendre » quand son propriétaire n'est pas là pour le recevoir.
 */
final class Stakes {
    private static final double RETURN_DISTANCE = 16;

    private record Owed(UUID owner, ItemStack stack) {}

    private final ItemStack[] items;
    private final @Nullable UUID[] owners;
    private final boolean[] ready;
    private final List<Owed> owed = new ArrayList<>();

    Stakes(int seats) {
        items = new ItemStack[seats];
        Arrays.fill(items, ItemStack.EMPTY);
        owners = new UUID[seats];
        ready = new boolean[seats];
    }

    boolean any() {
        for (ItemStack stack : items) {
            if (!stack.isEmpty()) return true;
        }
        return false;
    }

    boolean has(int seat) {
        return !items[seat].isEmpty();
    }

    /** Tout changement de mise ou de joueur annule les accords déjà donnés. */
    void clearReady() {
        Arrays.fill(ready, false);
    }

    void setReady(int seat) {
        ready[seat] = true;
    }

    boolean everyoneReady() {
        for (boolean r : ready) {
            if (!r) return false;
        }
        return true;
    }

    List<ItemStack> copyItems() {
        List<ItemStack> copy = new ArrayList<>();
        for (ItemStack stack : items) copy.add(stack.copy());
        return copy;
    }

    int readyBits() {
        int bits = 0;
        for (int s = 0; s < ready.length; s++) {
            if (ready[s]) bits |= 1 << s;
        }
        return bits;
    }

    /** Prend toute la pile d'une case de la barre d'objets. */
    boolean take(ServerPlayer player, int seat, int slot) {
        if (has(seat) || slot < 0 || slot > 8) return false;
        ItemStack held = player.getInventory().getItem(slot);
        if (held.isEmpty()) return false;
        items[seat] = held.copy();
        owners[seat] = player.getUUID();
        player.getInventory().setItem(slot, ItemStack.EMPTY);
        clearReady();
        ready[seat] = true;
        return true;
    }

    /** Rend sa mise à celui qui l'avait posée. */
    void refund(@Nullable ServerPlayer player, int seat) {
        if (!has(seat)) return;
        UUID owner = owners[seat];
        give(player, owner, remove(seat));
        clearReady();
    }

    /** Distribue tout au camp gagnant. players et ids suivent l'ordre des places. */
    void payOut(int winner, @Nullable ServerPlayer[] players, @Nullable UUID[] ids) {
        boolean[] hasStake = new boolean[items.length];
        boolean[] present = new boolean[items.length];
        for (int s = 0; s < items.length; s++) {
            hasStake[s] = has(s);
            present[s] = ids[s] != null;
        }
        int[] receivers = StakeSplit.split(hasStake, present, winner);
        for (int s = 0; s < items.length; s++) {
            if (receivers[s] < 0) continue;
            UUID owner = owners[s];
            UUID receiver = ids[receivers[s]] != null ? ids[receivers[s]] : owner;
            give(players[receivers[s]], receiver, remove(s));
        }
        clearReady();
    }

    private ItemStack remove(int seat) {
        ItemStack stack = items[seat];
        items[seat] = ItemStack.EMPTY;
        owners[seat] = null;
        return stack;
    }

    private void give(@Nullable ServerPlayer player, @Nullable UUID owner, ItemStack stack) {
        // Un mort perdrait l'objet en réapparaissant : on le garde pour lui.
        if (player != null && player.isAlive()) {
            player.getInventory().placeItemBackInInventory(stack, Prediction.SERVER_ONLY);
        } else if (owner != null) {
            owed.add(new Owed(owner, stack));
        }
    }

    /** Rend ce qui est dû aux joueurs revenus près de la table. Vrai si quelque chose a été rendu. */
    boolean returnOwed(ServerLevel level, double x, double y, double z) {
        if (owed.isEmpty()) return false;
        boolean changed = false;
        for (ServerPlayer player : level.players()) {
            if (!player.isAlive() || player.distanceToSqr(x, y, z) > RETURN_DISTANCE * RETURN_DISTANCE) continue;
            for (int i = owed.size() - 1; i >= 0; i--) {
                if (!owed.get(i).owner().equals(player.getUUID())) continue;
                player.getInventory().placeItemBackInInventory(owed.remove(i).stack(), Prediction.SERVER_ONLY);
                player.sendOverlayMessage(Component.translatable("airhockey.stake_returned"));
                changed = true;
            }
        }
        return changed;
    }

    /** Table détruite : chacun récupère sa mise, ou elle tombe au sol s'il n'est pas là. */
    void releaseAll(ServerLevel level, BlockPos pos) {
        for (int s = 0; s < items.length; s++) {
            if (!has(s)) continue;
            UUID owner = owners[s];
            owed.add(new Owed(owner, remove(s)));
        }
        returnOwed(level, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5);
        for (Owed entry : owed) Block.popResource(level, pos, entry.stack());
        owed.clear();
        clearReady();
    }

    /** Une mise en cours est sauvegardée comme « à rendre » : après un arrêt du serveur, la partie n'existe plus. */
    void save(ValueOutput output) {
        List<Owed> all = new ArrayList<>(owed);
        for (int s = 0; s < items.length; s++) {
            if (has(s)) all.add(new Owed(owners[s], items[s]));
        }
        output.putInt("owed", all.size());
        for (int i = 0; i < all.size(); i++) {
            output.store("owed_owner_" + i, UUIDUtil.CODEC, all.get(i).owner());
            output.store("owed_item_" + i, ItemStack.CODEC, all.get(i).stack());
        }
    }

    void load(ValueInput input) {
        owed.clear();
        int count = input.getIntOr("owed", 0);
        for (int i = 0; i < count; i++) {
            UUID owner = input.read("owed_owner_" + i, UUIDUtil.CODEC).orElse(null);
            ItemStack stack = input.read("owed_item_" + i, ItemStack.CODEC).orElse(ItemStack.EMPTY);
            if (owner != null && !stack.isEmpty()) owed.add(new Owed(owner, stack));
        }
    }
}
