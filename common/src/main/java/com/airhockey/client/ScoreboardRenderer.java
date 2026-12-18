package com.airhockey.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.airhockey.block.ScoreboardBlock;
import com.airhockey.block.ScoreboardBlockEntity;
import com.airhockey.game.PlayerStats;
import java.util.List;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/** Écrit le classement sur le panneau, lisible même dans le noir. */
public class ScoreboardRenderer implements BlockEntityRenderer<ScoreboardBlockEntity, ScoreboardRenderer.State> {
    private static final int FULL_BRIGHT = 0xF000F0;
    private static final int WHITE = 0xFFFFFFFF;
    private static final int GREY = 0xFFB8C0CC;
    private static final int[] RANKS = {0xFFFFD84A, 0xFFDDE3EA, 0xFFE09A5A, GREY, GREY};

    /** Taille d'un pixel de texte, en blocs. */
    private static final float SCALE = 0.02F;
    private static final int LEFT = -66;
    private static final int RIGHT = 66;

    private final Font font;

    public ScoreboardRenderer(BlockEntityRendererProvider.Context context) {
        font = context.font();
    }

    public static class State extends BlockEntityRenderState {
        Direction facing = Direction.NORTH;
        boolean doubles;
        List<PlayerStats> rows = List.of();
    }

    @Override
    public State createRenderState() {
        return new State();
    }

    @Override
    public void extractRenderState(ScoreboardBlockEntity board, State state, float partialTick, Vec3 cameraPos,
            ModelFeatureRenderer.@Nullable CrumblingOverlay crumbling) {
        BlockEntityRenderer.super.extractRenderState(board, state, partialTick, cameraPos, crumbling);
        state.facing = board.getBlockState().getValue(ScoreboardBlock.FACING);
        state.doubles = board.doubles();
        state.rows = board.rows();
    }

    @Override
    public void submit(State state, PoseStack poseStack, SubmitNodeCollector collector, CameraRenderState camera) {
        poseStack.pushPose();
        // Centre du panneau, juste devant la plaque (épaisse de 2 pixels contre le mur).
        float out = -0.5F + 2 / 16F + 0.01F;
        poseStack.translate(0.5F + state.facing.getStepX() * out, 1.0F, 0.5F + state.facing.getStepZ() * out);
        poseStack.rotateDegrees(Axis.YP, -state.facing.toYRot());
        poseStack.scale(SCALE, -SCALE, SCALE);

        centered(collector, poseStack, Component.translatable(state.doubles ? "airhockey.board.doubles" : "airhockey.board.duel"), -39, WHITE);
        if (state.rows.isEmpty()) {
            centered(collector, poseStack, Component.translatable("airhockey.board.empty"), -4, GREY);
        }
        for (int i = 0; i < Math.min(state.rows.size(), ScoreboardBlockEntity.ROWS); i++) {
            PlayerStats row = state.rows.get(i);
            int y = -24 + i * 13;
            text(collector, poseStack, Component.literal(Integer.toString(i + 1)), LEFT, y, RANKS[i]);
            text(collector, poseStack, Component.literal(font.plainSubstrByWidth(row.name(), 66)), LEFT + 12, y, WHITE);
            right(collector, poseStack, Component.translatable("airhockey.board.wins", row.wins()), RIGHT - 28, y, RANKS[i]);
            right(collector, poseStack, Component.literal(row.winPercent() + "%"), RIGHT, y, GREY);
        }
        poseStack.popPose();
    }

    private void centered(SubmitNodeCollector collector, PoseStack poseStack, Component text, int y, int color) {
        text(collector, poseStack, text, -font.width(text) / 2F, y, color);
    }

    private void right(SubmitNodeCollector collector, PoseStack poseStack, Component text, int x, int y, int color) {
        text(collector, poseStack, text, x - font.width(text), y, color);
    }

    private static void text(SubmitNodeCollector collector, PoseStack poseStack, Component text, float x, float y, int color) {
        collector.submitText(poseStack, x, y, text.getVisualOrderText(), false, Font.DisplayMode.NORMAL, FULL_BRIGHT, color, 0, 0);
    }

    /** Méthode ajoutée par NeoForge, voir {@link AirHockeyRenderer#getRenderBoundingBox}. */
    public AABB getRenderBoundingBox(ScoreboardBlockEntity board) {
        return new AABB(board.getBlockPos()).inflate(2);
    }
}
