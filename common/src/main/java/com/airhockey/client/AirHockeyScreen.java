package com.airhockey.client;

import java.util.List;
import com.airhockey.block.AirHockeyBlockEntity;
import com.airhockey.game.BonusType;
import com.airhockey.game.Bonuses;
import com.airhockey.game.BotLevel;
import com.airhockey.game.CameraRig;
import com.airhockey.game.ClientTable;
import com.airhockey.game.MalletStyle;
import com.airhockey.game.PlayerStats;
import com.airhockey.game.TableSpec;
import com.airhockey.game.TableState;
import com.airhockey.mixin.HudAccessor;
import com.airhockey.net.ActionPayload;
import com.airhockey.net.LeaderboardPayload;
import com.airhockey.net.MalletPayload;
import com.airhockey.platform.Platform;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.Marker;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

/**
 * Écran transparent ouvert pendant la partie. Comme tout écran, il libère la souris :
 * la tête du joueur ne tourne plus et le curseur pilote le mallet.
 */
public class AirHockeyScreen extends Screen {
    private static final int RED = 0xFFFF5A52;
    private static final int BLUE = 0xFF4FA3FF;
    private static final int WHITE = 0xFFFFFFFF;
    private static final int SHADE = 0xA0101418;

    private final AirHockeyBlockEntity table;
    private final TableSpec spec;
    /** Camp du joueur : 0 = rouge, 1 = bleu. */
    private final int side;
    private final int seat;
    private Button botButton;
    private Button rematchButton;
    private Button effectsButton;
    private Button airButton;
    private Button malletButton;
    private Button levelButton;
    private Button bonusButton;
    private Button stakeButton;
    private Button previousSlotButton;
    private Button nextSlotButton;
    private Button readyButton;
    private Button boardButton;
    private Button boardModeButton;

    // ---- Classement ----
    private final LeaderboardPayload[] boards = new LeaderboardPayload[2];
    private boolean showBoard;
    private boolean boardDoubles;

    // ---- Mises, telles que le serveur les annonce ----
    private List<ItemStack> stakes = List.of();
    private int readyBits;
    private int stakeSlot = -1;
    /** Des objets étaient en jeu au début de la partie affichée. */
    private boolean stakedMatch;

    // ---- Mallets ----
    /** Victoires avant le match en cours, ou -1 ; sert à annoncer un nouveau mallet. */
    private int winsBefore = -1;
    /** Ce que décrit l'infobulle actuelle du bouton. */
    private int tooltipWins = -1;

    private boolean cameraTaken;
    private boolean hudWasHidden;
    private CameraType previousCameraType;
    private Entity cameraEntity;
    private CameraRig rig;
    private int rigFov = -1;
    private int rigWidth = -1;
    private int rigHeight = -1;

    public AirHockeyScreen(AirHockeyBlockEntity table, int seat) {
        super(Component.translatable("block.airhockey.air_hockey_table"));
        this.table = table;
        this.spec = table.spec();
        this.seat = seat;
        this.boardDoubles = table.spec().teamSize() > 1;
        this.side = TableSpec.team(seat);
        table.client().sit(seat);
    }

    boolean isFor(BlockPos pos) {
        return table.getBlockPos().equals(pos);
    }

    @Override
    protected void init() {
        int w = 170;
        botButton = addRenderableWidget(Button.builder(Component.translatable(spec.teamSize() > 1 ? "airhockey.fill_bots" : "airhockey.play_bot"), b -> act(ActionPayload.PLAY_BOT))
                .bounds((width - w) / 2, height - 30, w, 20).build());
        rematchButton = addRenderableWidget(Button.builder(Component.translatable("airhockey.rematch"), b -> act(ActionPayload.REMATCH))
                .bounds((width - w) / 2, height - 30, w, 20).build());
        effectsButton = addRenderableWidget(Button.builder(effectsLabel(), b -> {
            ClientOptions.togglePuckEffects();
            b.setMessage(effectsLabel());
        }).bounds(width / 2 - 152, height - 78, 118, 20).build());
        airButton = addRenderableWidget(Button.builder(airLabel(), b -> {
            ClientOptions.toggleAirSound();
            b.setMessage(airLabel());
        }).bounds(width / 2 - 32, height - 78, 78, 20).build());
        malletButton = addRenderableWidget(Button.builder(malletLabel(), b -> act(ActionPayload.NEXT_MALLET))
                .bounds(width / 2 + 48, height - 78, 104, 20).build());
        tooltipWins = -1;
        levelButton = addRenderableWidget(Button.builder(levelLabel(), b -> act(ActionPayload.NEXT_BOT_LEVEL))
                .bounds(width / 2 + 2, height - 54, 150, 20).build());
        bonusButton = addRenderableWidget(Button.builder(bonusLabel(), b -> act(ActionPayload.TOGGLE_BONUSES))
                .bounds(width / 2 - 152, height - 54, 150, 20).build());
        if (stakeSlot < 0 && minecraft.player != null) stakeSlot = minecraft.player.getInventory().getSelectedSlot();
        previousSlotButton = addRenderableWidget(Button.builder(Component.literal("<"), b -> stakeSlot = (stakeSlot + 8) % 9)
                .bounds(width / 2 - 152, height - 102, 20, 20).build());
        nextSlotButton = addRenderableWidget(Button.builder(Component.literal(">"), b -> stakeSlot = (stakeSlot + 1) % 9)
                .bounds(width / 2 + 132, height - 102, 20, 20).build());
        stakeButton = addRenderableWidget(Button.builder(stakeLabel(), b -> act(hasStake(seat) ? ActionPayload.UNSTAKE : ActionPayload.STAKE_SLOT + stakeSlot))
                .bounds(width / 2 - 130, height - 102, 260, 20).build());
        readyButton = addRenderableWidget(Button.builder(Component.translatable("airhockey.ready"), b -> act(ActionPayload.READY))
                .bounds((width - w) / 2, height - 30, w, 20).build());
        boardButton = addRenderableWidget(Button.builder(Component.translatable("airhockey.board.open"), b -> {
            showBoard = !showBoard;
            if (showBoard) act(ActionPayload.LEADERBOARD);
            updateButtons();
        }).bounds(width - 96, height - 30, 90, 20).build());
        boardModeButton = addRenderableWidget(Button.builder(Component.translatable("airhockey.board.switch"), b -> {
            boardDoubles = !boardDoubles;
            updateButtons();
        }).bounds(width / 2 - 60, height - 30, 120, 20).build());
        updateButtons();
        takeCamera();
    }

    void setLeaderboard(LeaderboardPayload board) {
        boards[board.doubles() ? 1 : 0] = board;
    }

    private static Component effectsLabel() {
        return Component.translatable(ClientOptions.puckEffects() ? "airhockey.puck_effects_on" : "airhockey.puck_effects_off");
    }

    private static Component airLabel() {
        return Component.translatable(ClientOptions.airSound() ? "airhockey.air_on" : "airhockey.air_off");
    }

    private static Component malletName(MalletStyle style) {
        return Component.translatable("airhockey.mallet." + style.name);
    }

    private Component malletLabel() {
        return Component.translatable("airhockey.mallet", malletName(MalletStyle.byId(table.client().state().styles()[seat])));
    }

    private void updateMallet(int phase) {
        malletButton.setMessage(malletLabel());
        int wins = table.client().state().wins()[seat];
        if (phase == TableState.COUNTDOWN || phase == TableState.PLAYING && winsBefore < 0) winsBefore = wins;
        if (wins == tooltipWins) return;
        tooltipWins = wins;
        MalletStyle locked = MalletStyle.nextLocked(wins);
        malletButton.setTooltip(Tooltip.create(locked == null ? Component.translatable("airhockey.mallet.all", wins)
                : Component.translatable("airhockey.mallet.next", malletName(locked), locked.wins, wins)));
    }

    /** Mallet gagné avec le match qui vient de finir, ou null. */
    private MalletStyle unlocked(TableState state) {
        if (state.phase() != TableState.FINISHED || winsBefore < 0) return null;
        MalletStyle best = MalletStyle.best(state.wins()[seat]);
        return best == MalletStyle.best(winsBefore) ? null : best;
    }

    /** Vrai tant que le joueur est à table. */
    public static boolean isOpen() {
        return Minecraft.getInstance().gui.screen() instanceof AirHockeyScreen;
    }

    private Component levelLabel() {
        return Component.translatable("airhockey.bot_level." + BotLevel.byId(table.client().state().botLevel()).name);
    }

    void setStakes(List<ItemStack> stakes, int readyBits) {
        this.stakes = stakes;
        this.readyBits = readyBits;
    }

    private boolean hasStake(int who) {
        return who < stakes.size() && !stakes.get(who).isEmpty();
    }

    private boolean anyStake() {
        for (int s = 0; s < stakes.size(); s++) {
            if (hasStake(s)) return true;
        }
        return false;
    }

    private boolean isReady(int who) {
        return (readyBits >> who & 1) != 0;
    }

    /** Nom d'origine de l'objet, pas celui donné à l'enclume : on ne fait pas passer de la terre pour du diamant. */
    private static Component describe(ItemStack stack) {
        return Component.translatable("airhockey.stake_item", stack.getCount(), stack.getItemName());
    }

    private Component stakeLabel() {
        if (hasStake(seat)) return Component.translatable("airhockey.unstake");
        ItemStack stack = minecraft.player == null ? ItemStack.EMPTY : minecraft.player.getInventory().getItem(Math.max(0, stakeSlot));
        if (stack.isEmpty()) return Component.translatable("airhockey.stake_empty", stakeSlot + 1);
        return Component.translatable("airhockey.stake", describe(stack));
    }

    private Component bonusLabel() {
        return Component.translatable(table.client().state().bonusesOn() ? "airhockey.bonuses_on" : "airhockey.bonuses_off");
    }

    private void act(int action) {
        Platform.INSTANCE.sendToServer(new ActionPayload(table.getBlockPos(), action));
    }

    private void updateButtons() {
        int phase = table.client().state().phase();
        boolean staked = anyStake();
        if (phase == TableState.WAITING) stakedMatch = false;
        else if (staked) stakedMatch = true;
        botButton.setVisible(phase == TableState.WAITING && !staked);
        readyButton.setVisible(phase == TableState.WAITING && staked && !isReady(seat));
        boolean canStake = (phase == TableState.WAITING || phase == TableState.COUNTDOWN) && !hasBots();
        stakeButton.setVisible(canStake);
        stakeButton.setMessage(stakeLabel());
        previousSlotButton.setVisible(canStake && !hasStake(seat));
        nextSlotButton.setVisible(canStake && !hasStake(seat));
        rematchButton.setVisible(phase == TableState.FINISHED);
        // Réglages de la table, communs à tous les joueurs assis.
        boolean betweenGames = phase == TableState.WAITING || phase == TableState.FINISHED;
        levelButton.setVisible(betweenGames);
        bonusButton.setVisible(betweenGames);
        bonusButton.setMessage(bonusLabel());
        levelButton.setMessage(levelLabel());
        // Caché pendant le jeu : la souris sert au mallet.
        boolean calm = phase != TableState.PLAYING && phase != TableState.GOAL;
        effectsButton.setVisible(calm);
        airButton.setVisible(calm);
        malletButton.setVisible(calm);
        updateMallet(phase);

        if (!betweenGames) showBoard = false;
        boardButton.setVisible(betweenGames);
        boardButton.setMessage(Component.translatable(showBoard ? "airhockey.board.close" : "airhockey.board.open"));
        boardModeButton.setVisible(showBoard);
        boardModeButton.setMessage(Component.translatable(boardDoubles ? "airhockey.board.see_duel" : "airhockey.board.see_doubles"));
        if (showBoard) {
            for (Button button : new Button[] {botButton, rematchButton, effectsButton, airButton, malletButton, levelButton, bonusButton,
                    stakeButton, previousSlotButton, nextSlotButton, readyButton}) {
                button.setVisible(false);
            }
        }
    }

    private boolean hasBots() {
        for (String name : table.client().state().names()) {
            if (name.equals("Bot")) return true;
        }
        return false;
    }

    // ---- Caméra ----

    private void takeCamera() {
        if (minecraft.level == null || minecraft.player == null) return;
        if (!cameraTaken) {
            cameraTaken = true;
            previousCameraType = minecraft.options.getCameraType();
            HudAccessor hud = (HudAccessor) minecraft.gui.hud;
            hudWasHidden = hud.airhockey$isHidden();
            // Entité purement locale, jamais ajoutée au monde : elle sert juste de point de vue.
            cameraEntity = new Marker(EntityTypes.MARKER, minecraft.level);
        }
        ((HudAccessor) minecraft.gui.hud).airhockey$setHidden(true);
        minecraft.options.setCameraType(CameraType.FIRST_PERSON);
        placeCamera();
        minecraft.setCameraEntity(cameraEntity);
    }

    private void placeCamera() {
        int fov = minecraft.options.fov().get();
        if (rig != null && fov == rigFov && width == rigWidth && height == rigHeight) return;
        rigFov = fov;
        rigWidth = width;
        rigHeight = height;
        Direction look = side == 0 ? table.facing() : table.facing().getOpposite();
        rig = new CameraRig(spec, look.getStepX(), look.getStepZ(), fov, (double) width / Math.max(1, height));

        Vec3 c = table.center();
        cameraEntity.setPos(c.x + rig.x, c.y + rig.y, c.z + rig.z);
        cameraEntity.setYRot(rig.yaw);
        cameraEntity.setXRot(rig.pitch);
        // Anciennes valeurs = nouvelles valeurs, sinon la caméra serait interpolée depuis (0, 0, 0).
        cameraEntity.xo = cameraEntity.getX();
        cameraEntity.yo = cameraEntity.getY();
        cameraEntity.zo = cameraEntity.getZ();
        cameraEntity.yRotO = rig.yaw;
        cameraEntity.xRotO = rig.pitch;
    }

    @Override
    public void removed() {
        super.removed();
        table.client().leave();
        if (cameraTaken) {
            cameraTaken = false;
            ((HudAccessor) minecraft.gui.hud).airhockey$setHidden(hudWasHidden);
            minecraft.options.setCameraType(previousCameraType);
            if (minecraft.player != null) minecraft.setCameraEntity(minecraft.player);
        }
        if (minecraft.getConnection() != null) act(ActionPayload.LEAVE);
    }

    // ---- Jeu ----

    @Override
    public void tick() {
        super.tick();
        if (table.isRemoved() || minecraft.level == null) {
            onClose();
            return;
        }
        updateButtons();
        ClientTable client = table.client();
        int seq = client.nextSequence(AirHockeyClient.now());
        Platform.INSTANCE.sendToServer(new MalletPayload(
                table.getBlockPos(), seq, (float) client.localTargetX(), (float) client.localTargetY()));
    }

    private void aim() {
        double mx = minecraft.mouseHandler.getScaledXPos(minecraft.getWindow());
        double my = minecraft.mouseHandler.getScaledYPos(minecraft.getWindow());
        double[] hit = rig.unproject(mx, my, width, height);
        if (hit == null) return;
        Direction f = table.facing();
        Direction r = f.getClockWise();
        table.client().aimLocal(
                hit[0] * f.getStepX() + hit[1] * f.getStepZ(),
                hit[0] * r.getStepX() + hit[1] * r.getStepZ());
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor graphics) {
        // Surtout pas de flou ni d'assombrissement : on doit voir la table.
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics) {
        if (cameraTaken) {
            placeCamera();
            aim();
        }
        super.extractRenderState(graphics);
        drawGame(graphics);
        drawToasts(graphics);
    }

    /**
     * Notifications du jeu (succès, recettes). Minecraft ne les dessine pas quand l'interface est masquée,
     * on la rend donc visible juste le temps de les afficher.
     */
    private void drawToasts(GuiGraphicsExtractor graphics) {
        HudAccessor hud = (HudAccessor) minecraft.gui.hud;
        // Masquée par le joueur lui-même avec F1 : on respecte son choix.
        if (!cameraTaken || hudWasHidden || !hud.airhockey$isHidden()) return;
        graphics.nextStratum();
        hud.airhockey$setHidden(false);
        try {
            minecraft.gui.toastManager().extractRenderState(graphics);
        } finally {
            hud.airhockey$setHidden(true);
        }
    }

    private void drawGame(GuiGraphicsExtractor graphics) {
        TableState state = table.client().state();
        int mid = width / 2;
        int half = spec.teamSize() > 1 ? 160 : 110;
        graphics.fill(mid - half, 6, mid + half, 30, SHADE);
        // Le camp du joueur local est toujours affiché à gauche.
        drawSide(graphics, state, side, mid - half + 6, half - 36, false);
        drawSide(graphics, state, 1 - side, mid + half - 6, half - 36, true);
        String score = state.scores()[side] + " - " + state.scores()[1 - side];
        graphics.centeredText(font, score, mid, 14, WHITE);

        if (showBoard) {
            drawBoard(graphics, mid);
            return;
        }
        drawEffects(graphics, state, mid, half);
        int stakesBottom = drawStakes(graphics, state, mid);

        Component message = message(state);
        if (message != null) {
            int box = font.width(message) / 2 + 8;
            int y = Math.max(height / 4, stakesBottom + 10);
            graphics.fill(mid - box, y - 6, mid + box, y + 14, SHADE);
            graphics.centeredText(font, message, mid, y, WHITE);
            MalletStyle unlocked = unlocked(state);
            if (unlocked != null) {
                Component news = Component.translatable("airhockey.mallet.unlocked", malletName(unlocked));
                int newsHalf = font.width(news) / 2 + 8;
                graphics.fill(mid - newsHalf, y + 16, mid + newsHalf, y + 32, SHADE);
                graphics.centeredText(font, news, mid, y + 20, 0xFFFFD84A);
            }
        }
        graphics.text(font, Component.translatable("airhockey.leave_hint"), 6, height - 14, 0xB0FFFFFF, true);
    }

    private void drawSide(GuiGraphicsExtractor graphics, TableState state, int who, int x, int room, boolean alignRight) {
        StringBuilder team = new StringBuilder();
        for (int s = who; s < state.seats(); s += 2) {
            if (!team.isEmpty()) team.append(" & ");
            team.append(state.names()[s].isEmpty() ? "..." : state.names()[s]);
        }
        String name = font.plainSubstrByWidth(team.toString(), room);
        graphics.text(font, name, alignRight ? x - font.width(name) : x, 14, who == 0 ? RED : BLUE, true);
    }

    /** Bonus en cours et secondes restantes : chaque équipe de son côté, les effets communs au milieu. */
    private void drawEffects(GuiGraphicsExtractor graphics, TableState state, int mid, int half) {
        int[] effects = state.effects();
        for (int team = 0; team < 2; team++) {
            int y = 34;
            int color = team == 0 ? RED : BLUE;
            for (int slot : new int[] {Bonuses.SHRINK_0 + team, Bonuses.GIANT_0 + team}) {
                if (effects[slot] <= 0) continue;
                Component text = effect(slot < Bonuses.GIANT_0 ? BonusType.SHRINK : BonusType.GIANT, effects[slot]);
                graphics.text(font, text, team == side ? mid - half : mid + half - font.width(text), y, color, true);
                y += 11;
            }
        }
        int y = 34;
        if (effects[Bonuses.FIRE] > 0) {
            graphics.centeredText(font, effect(BonusType.FIRE, effects[Bonuses.FIRE]), mid, y, 0xFFFFA03A);
            y += 11;
        }
        if (state.phase() == TableState.PLAYING && (state.matchPoint(0) || state.matchPoint(1))) {
            boolean both = state.matchPoint(0) && state.matchPoint(1);
            graphics.centeredText(font, Component.translatable(both ? "airhockey.deciding_point" : "airhockey.match_point"), mid, y,
                    both ? 0xFFFFE65A : state.matchPoint(0) ? RED : BLUE);
            y += 11;
        }
        if (Integer.bitCount(state.activePucks()) > 1) {
            graphics.centeredText(font, Component.translatable("airhockey.bonus.double"), mid, y, 0xFF6FD8FF);
        }
    }

    private void drawBoard(GuiGraphicsExtractor graphics, int mid) {
        int left = mid - 152;
        LeaderboardPayload board = boards[boardDoubles ? 1 : 0];
        graphics.fill(left, 34, mid + 152, 206, 0xD8101418);
        graphics.centeredText(font, Component.translatable(boardDoubles ? "airhockey.board.doubles" : "airhockey.board.duel"), mid, 39, WHITE);
        drawRow(graphics, left, 53, "#", Component.translatable("airhockey.board.player").getString(), new String[] {
            Component.translatable("airhockey.board.col_wins").getString(),
            Component.translatable("airhockey.board.col_losses").getString(), "%",
            Component.translatable("airhockey.board.col_goals").getString(),
            Component.translatable("airhockey.board.col_best").getString()}, 0xFF9AA4B2);
        if (board == null) return;
        if (board.rows().isEmpty()) {
            graphics.centeredText(font, Component.translatable("airhockey.board.empty"), mid, 100, 0xFFB8C0CC);
        }
        for (int i = 0; i < board.rows().size(); i++) {
            drawStats(graphics, left, 67 + i * 12, i + 1, board.rows().get(i), i + 1 == board.myRank() ? 0xFFFFD84A : WHITE);
        }
        graphics.fill(left + 6, 188, mid + 146, 189, 0x60FFFFFF);
        if (board.myRank() > 0) {
            drawStats(graphics, left, 193, board.myRank(), board.mine(), 0xFFFFD84A);
        } else {
            graphics.centeredText(font, Component.translatable("airhockey.board.not_ranked"), mid, 193, 0xFFB8C0CC);
        }
    }

    private void drawStats(GuiGraphicsExtractor graphics, int left, int y, int rank, PlayerStats s, int color) {
        drawRow(graphics, left, y, Integer.toString(rank), s.name(), new String[] {
            Integer.toString(s.wins()), Integer.toString(s.losses()), Integer.toString(s.winPercent()),
            s.scored() + "-" + s.conceded(), s.streak() + "/" + s.best()}, color);
    }

    private void drawRow(GuiGraphicsExtractor graphics, int left, int y, String rank, String name, String[] values, int color) {
        int[] rights = {142, 168, 198, 250, 298};
        graphics.text(font, rank, left + 6, y, color, true);
        graphics.text(font, font.plainSubstrByWidth(name, 92), left + 26, y, color, true);
        for (int i = 0; i < values.length; i++) {
            graphics.text(font, values[i], left + rights[i] - font.width(values[i]), y, color, true);
        }
    }

    /**
     * Ce que chacun met en jeu, avec l'infobulle complète de l'objet au survol.
     *
     * @return bas de la liste
     */
    private int drawStakes(GuiGraphicsExtractor graphics, TableState state, int mid) {
        boolean beforeGame = state.phase() == TableState.WAITING || state.phase() == TableState.COUNTDOWN;
        if (!beforeGame || !anyStake()) return 0;
        int y = 34;
        for (int s = 0; s < state.seats(); s++) {
            if (state.names()[s].isEmpty()) continue;
            Component what = hasStake(s) ? describe(stakes.get(s)) : Component.translatable("airhockey.stake_none");
            Component line = Component.translatable(isReady(s) ? "airhockey.stake_line_ready" : "airhockey.stake_line", state.names()[s], what);
            int w = font.width(line) + 20;
            int x = mid - w / 2;
            graphics.fill(x - 4, y, x + w + 4, y + 18, SHADE);
            if (hasStake(s)) {
                graphics.fakeItem(stakes.get(s), x, y + 1);
                if (graphics.mouseX() >= x - 4 && graphics.mouseX() < x + w + 4 && graphics.mouseY() >= y && graphics.mouseY() < y + 18) {
                    graphics.setTooltipForNextFrame(font, stakes.get(s), graphics.mouseX(), graphics.mouseY());
                }
            }
            graphics.text(font, line, x + 20, y + 5, TableSpec.team(s) == 0 ? RED : BLUE, true);
            y += 19;
        }
        return y;
    }

    private static Component effect(BonusType type, int ticks) {
        return Component.translatable("airhockey.bonus." + type.name, (ticks + 19) / 20);
    }

    private Component waiting(TableState state) {
        int present = 0;
        for (String name : state.names()) {
            if (!name.isEmpty()) present++;
        }
        if (present == state.seats() && anyStake()) return Component.translatable("airhockey.waiting_ready");
        if (spec.teamSize() == 1) return Component.translatable("airhockey.waiting");
        return Component.translatable("airhockey.waiting_players", present, state.seats());
    }

    private Component message(TableState state) {
        return switch (state.phase()) {
            case TableState.WAITING -> waiting(state);
            case TableState.COUNTDOWN -> Component.literal(Integer.toString(state.timer() / 20 + 1));
            case TableState.GOAL -> Component.translatable("airhockey.goal");
            case TableState.FINISHED -> Component.translatable(
                    state.scores()[side] > state.scores()[1 - side] ? (stakedMatch ? "airhockey.won_stakes" : "airhockey.won")
                            : stakedMatch ? "airhockey.lost_stakes" : "airhockey.lost");
            default -> null;
        };
    }
}
