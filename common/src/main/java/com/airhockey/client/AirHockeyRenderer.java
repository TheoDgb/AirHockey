package com.airhockey.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.airhockey.AirHockey;
import com.airhockey.block.AirHockeyBlockEntity;
import com.airhockey.block.AirHockeyTableBlock;
import com.airhockey.block.TableSkin;
import com.airhockey.game.BonusType;
import com.airhockey.game.Bonuses;
import com.airhockey.game.ClientTable;
import com.airhockey.game.HockeySim;
import com.airhockey.game.MalletStyle;
import com.airhockey.game.TableSpec;
import com.airhockey.game.TableState;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/** Dessine ce qui bouge : le palet, les mallets et les voyants de score. La table est un modèle de bloc. */
public class AirHockeyRenderer implements BlockEntityRenderer<AirHockeyBlockEntity, AirHockeyRenderer.State> {
    private static final Identifier WHITE = AirHockey.id("textures/entity/white.png");
    private static final int MINE = 0xFFFFD84A;
    private static final int FIRE_EDGE = 0xFFFF6A14;
    private static final int FIRE_TOP = 0xFFFFD24A;
    private static final int OFF = 0xFF3A3F46;
    /** Lumière maximale (bloc 15, ciel 15) : reste visible dans le noir complet. */
    private static final int FULL_BRIGHT = 0xF000F0;

    public AirHockeyRenderer(BlockEntityRendererProvider.Context context) {}

    public static class State extends BlockEntityRenderState {
        float centerX, centerZ, fx, fz;
        TableSpec spec = TableSpec.DUEL;
        TableSkin skin = TableSkin.CLASSIC;
        int localSeat = -1;
        final float[] mallets = new float[TableSpec.MAX_SEATS * 2];
        final float[] malletRadius = new float[TableSpec.MAX_SEATS];
        final MalletStyle[] styles = new MalletStyle[TableSpec.MAX_SEATS];
        final float[] puckX = new float[HockeySim.MAX_PUCKS];
        final float[] puckY = new float[HockeySim.MAX_PUCKS];
        final boolean[] showPuck = new boolean[HockeySim.MAX_PUCKS];
        final float[][] trail = new float[HockeySim.MAX_PUCKS][ClientTable.TRAIL_POINTS * 3];
        final int[] trailSize = new int[HockeySim.MAX_PUCKS];
        final int[] trailTeam = new int[HockeySim.MAX_PUCKS];
        boolean fire;
        final boolean[] shrunk = new boolean[2];
        /** Buts à défendre absolument : le prochain encaissé perd le match. */
        final boolean[] lastStand = new boolean[2];
        @Nullable BonusType bonus;
        float bonusX, bonusY, time;
        int scoreA, scoreB;
    }

    @Override
    public State createRenderState() {
        return new State();
    }

    @Override
    public void extractRenderState(AirHockeyBlockEntity table, State state, float partialTick, Vec3 cameraPos,
            ModelFeatureRenderer.@Nullable CrumblingOverlay crumbling) {
        BlockEntityRenderer.super.extractRenderState(table, state, partialTick, cameraPos, crumbling);
        ClientTable client = table.client();
        client.frame(AirHockeyClient.now());

        state.spec = table.spec();
        state.skin = table.getBlockState().getValue(AirHockeyTableBlock.SKIN);
        state.localSeat = client.localSeat();
        float offset = (float) table.spec().centerOffset();
        Direction f = table.facing();
        Direction r = f.getClockWise();
        state.centerX = 0.5F + r.getStepX() * offset;
        state.centerZ = 0.5F + r.getStepZ() * offset;
        state.fx = f.getStepX();
        state.fz = f.getStepZ();
        for (int s = 0; s < state.spec.seats(); s++) {
            state.mallets[s * 2] = (float) client.malletX(s);
            state.mallets[s * 2 + 1] = (float) client.malletY(s);
            state.malletRadius[s] = (float) client.malletRadius(s);
            state.styles[s] = MalletStyle.byId(client.state().styles()[s]);
            int playerId = client.state().playerIds()[s];
            if (playerId >= 0) {
                // Sommet de la poignée du mallet
                ArmTargets.hold(playerId, table.toWorld(client.malletX(s), client.malletY(s), client.malletRadius(s) * 1.1));
            }
        }
        for (int p = 0; p < HockeySim.MAX_PUCKS; p++) {
            state.puckX[p] = (float) client.puckX(p);
            state.puckY[p] = (float) client.puckY(p);
            state.showPuck[p] = client.puckVisible(p);
            state.trailSize[p] = ClientOptions.puckEffects() ? client.copyTrail(p, state.trail[p]) : 0;
            state.trailTeam[p] = client.lastTeam(p);
        }
        TableState game = client.state();
        state.scoreA = game.scores()[0];
        state.scoreB = game.scores()[1];
        state.fire = game.effects()[Bonuses.FIRE] > 0;
        for (int team = 0; team < 2; team++) state.shrunk[team] = game.effects()[Bonuses.SHRINK_0 + team] > 0;
        for (int team = 0; team < 2; team++) state.lastStand[team] = game.matchPoint(1 - team);
        state.bonus = game.bonus() < 0 ? null : BonusType.values()[game.bonus() % BonusType.values().length];
        state.bonusX = game.bonusX();
        state.bonusY = game.bonusY();
        state.time = (float) (AirHockeyClient.now() % 1000);
    }

    @Override
    public void submit(State state, PoseStack poseStack, SubmitNodeCollector collector, CameraRenderState camera) {
        poseStack.pushPose();
        poseStack.translate(state.centerX, (float) AirHockeyBlockEntity.SURFACE_Y, state.centerZ);
        int light = state.lightCoords;
        collector.submitCustomGeometry(poseStack, RenderTypes.entitySolid(WHITE), (pose, buffer) ->
                draw(state,
                        (x, y, z, nx, ny, nz, color) -> vertex(buffer, pose, x, y, z, nx, ny, nz, color, light),
                        (x, y, z, nx, ny, nz, color) -> vertex(buffer, pose, x, y, z, nx, ny, nz, color, FULL_BRIGHT)));
        poseStack.popPose();
    }

    private static void vertex(VertexConsumer buffer, PoseStack.Pose pose, float x, float y, float z,
            float nx, float ny, float nz, int color, int light) {
        buffer.addVertex(pose, x, y, z)
                .setColor(color)
                .setUv(0.5F, 0.5F)
                .setOverlay(OverlayTexture.NO_OVERLAY)
                .setLight(light)
                .setNormal(pose, nx, ny, nz);
    }

    private static void draw(State s, Shapes3D.Sink out, Shapes3D.Sink glow) {
        TableSkin skin = s.skin;
        Shapes3D.Sink pieces = skin.glows ? glow : out;
        for (int i = 0; i < s.spec.seats(); i++) {
            float x = s.mallets[i * 2];
            float y = s.mallets[i * 2 + 1];
            boolean red = TableSpec.team(i) == 0;
            // À quatre, notre propre mallet a une poignée jaune pour ne pas le confondre.
            boolean mine = i == s.localSeat && s.spec.teamSize() > 1;
            MalletStyle style = s.styles[i];
            int team = red ? skin.red : skin.blue;
            Shapes3D.mallet(pieces, style.glows ? glow : pieces, worldX(s, x, y), worldZ(s, x, y), s.malletRadius[i],
                    team, mine ? MINE : style.knob(red ? skin.redKnob : skin.blueKnob, s.time),
                    turn -> style.shoulder(turn, team, s.time));
        }
        for (int p = 0; p < HockeySim.MAX_PUCKS; p++) {
            if (!s.showPuck[p]) continue;
            trail(s, p, glow);
            Shapes3D.puck(s.fire ? glow : pieces, worldX(s, s.puckX[p], s.puckY[p]), worldZ(s, s.puckX[p], s.puckY[p]),
                    (float) s.spec.puckRadius(), s.fire ? FIRE_EDGE : skin.puckEdge, s.fire ? FIRE_TOP : skin.puckTop);
        }
        if (s.bonus != null) {
            Shapes3D.bonus(glow, s.bonus, worldX(s, s.bonusX, s.bonusY), worldZ(s, s.bonusX, s.bonusY),
                    (float) Bonuses.radius(s.spec), s.time);
        }
        for (int team = 0; team < 2; team++) {
            if (s.lastStand[team]) goalAlarm(s, glow, team);
        }
        if (s.shrunk[0]) goalBlocks(s, glow, -1, skin.red);
        if (s.shrunk[1]) goalBlocks(s, glow, 1, skin.blue);
        // Voyants sur les deux grandes bandes : un par point marqué, lumineux une fois allumé.
        float stretch = (float) (s.spec.halfLength() / TableSpec.DUEL.halfLength());
        for (int i = 0; i < TableState.WIN_SCORE; i++) {
            float along = (0.22F + i * 0.16F) * stretch;
            for (int edge = -1; edge <= 1; edge += 2) {
                float across = edge * (s.spec.across() / 2F - 0.0625F);
                light(s, i < s.scoreA ? glow : out, -along, across, i < s.scoreA ? 0xFFFF6A5E : OFF);
                light(s, i < s.scoreB ? glow : out, along, across, i < s.scoreB ? 0xFF63B4FF : OFF);
            }
        }
    }

    /** Balle de match : le sol du but clignote. */
    private static void goalAlarm(State s, Shapes3D.Sink out, int team) {
        int end = team == 0 ? -1 : 1;
        float near = (float) s.spec.halfLength() * end;
        float across = (float) s.spec.goalHalf() * (s.shrunk[team] ? (float) HockeySim.SHRINK_FACTOR : 1);
        float ax = worldX(s, near, -across), az = worldZ(s, near, -across);
        float bx = worldX(s, near + 0.125F * end, across), bz = worldZ(s, near + 0.125F * end, across);
        float pulse = 0.5F + 0.5F * (float) Math.sin(s.time * 7);
        int color = 0xFF000000 | mix(0x30, 0xFF, pulse) << 16 | mix(0x18, 0xE6, pulse) << 8 | mix(0x10, 0x5A, pulse);
        Shapes3D.box(out, Math.min(ax, bx), 0, Math.min(az, bz), Math.max(ax, bx), 0.003F, Math.max(az, bz), color);
    }

    private static int mix(int from, int to, float t) {
        return Math.round(from + (to - from) * t);
    }

    /** Deux blocs qui ferment les côtés du but rétréci. */
    private static void goalBlocks(State s, Shapes3D.Sink out, int end, int color) {
        float near = (float) s.spec.halfLength() * end;
        float far = near + 0.125F * end;
        float outer = (float) s.spec.goalHalf();
        float inner = outer * (float) HockeySim.SHRINK_FACTOR;
        for (int side = -1; side <= 1; side += 2) {
            float ax = worldX(s, near, inner * side), az = worldZ(s, near, inner * side);
            float bx = worldX(s, far, outer * side), bz = worldZ(s, far, outer * side);
            Shapes3D.box(out, Math.min(ax, bx), 0, Math.min(az, bz), Math.max(ax, bx), 0.115F, Math.max(az, bz), color);
        }
    }

    /** Traînée lumineuse à la couleur du dernier camp qui a frappé. */
    private static void trail(State s, int p, Shapes3D.Sink glow) {
        int size = s.trailSize[p];
        int team = s.trailTeam[p];
        if (size < 2 || (team < 0 && !s.fire)) return;
        float width = (float) s.spec.puckRadius() * 0.8F;
        float[] points = new float[size * 3];
        for (int i = 0; i < size; i++) {
            float x = s.trail[p][i * 3];
            float y = s.trail[p][i * 3 + 1];
            points[i * 3] = worldX(s, x, y);
            points[i * 3 + 1] = worldZ(s, x, y);
            points[i * 3 + 2] = s.trail[p][i * 3 + 2] * width;
        }
        Shapes3D.ribbon(glow, points, size, 0.006F + 0.001F * p, s.fire ? FIRE_EDGE : team == 0 ? s.skin.red : s.skin.blue);
    }

    private static void light(State s, Shapes3D.Sink out, float x, float y, int color) {
        float size = s.spec.teamSize() > 1 ? 0.046F : 0.032F;
        Shapes3D.cone(out, worldX(s, x, y), worldZ(s, x, y), size, 0.125F, size * 0.75F, 0.14F, color);
    }

    // Repère de la table vers repère du monde : x suit FACING (fx, fz), y suit sa droite (-fz, fx).
    private static float worldX(State s, float x, float y) {
        return s.fx * x - s.fz * y;
    }

    private static float worldZ(State s, float x, float y) {
        return s.fz * x + s.fx * y;
    }

    /**
     * Redéfinit une méthode ajoutée par NeoForge (pas d'@Override : elle n'existe pas sur Fabric).
     * Sans elle, le palet disparaîtrait dès que le bloc central sort de l'écran.
     */
    public AABB getRenderBoundingBox(AirHockeyBlockEntity table) {
        return new AABB(table.getBlockPos()).inflate(3.5);
    }
}
