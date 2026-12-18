package com.airhockey.block;

import com.airhockey.AirHockey;
import com.airhockey.game.BonusType;
import com.airhockey.game.Bonuses;
import com.airhockey.game.BotLevel;
import com.airhockey.game.ClientTable;
import com.airhockey.game.HockeyBot;
import com.airhockey.game.HockeySim;
import com.airhockey.game.PlayerStats;
import com.airhockey.game.StallGuard;
import com.airhockey.game.TableSpec;
import com.airhockey.game.TableState;
import com.airhockey.net.ActionPayload;
import com.airhockey.net.MalletPayload;
import com.airhockey.net.SeatPayload;
import com.airhockey.net.StakesPayload;
import com.airhockey.net.StatePayload;
import com.airhockey.platform.Platform;
import java.util.Arrays;
import java.util.Random;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/** La partie elle-même : c'est le serveur qui fait autorité sur le palet et le score. */
public class AirHockeyBlockEntity extends BlockEntity {
    /** Hauteur de la surface de jeu dans le bloc. */
    public static final double SURFACE_Y = 13 / 16.0;

    private static final double TICK = 0.05;
    private static final double VIEW_DISTANCE = 48;
    private static final double MAX_PLAYER_DISTANCE = 8;

    private static final SoundEvent HIT = sound("hit");
    private static final SoundEvent WALL = sound("wall");
    private static final SoundEvent GOAL = sound("goal");
    private static final SoundEvent WIN = sound("win");
    private static final SoundEvent BEEP = sound("beep");
    private static final SoundEvent BONUS_APPEARS = sound("bonus_appears");
    private static final SoundEvent BONUS = sound("bonus");

    private static final int GOAL_TICKS = 30;

    // ---- Serveur ----
    private final TableSpec spec;
    private final HockeySim sim;
    private final @Nullable UUID[] seats;
    private final boolean[] bots;
    private final int[] scores = new int[2];
    private final int[] acks;
    private final Stakes stakes;
    /** Match entre vrais joueurs uniquement : il compte pour le classement. */
    private boolean ranked;
    private final @Nullable UUID[] participants;
    private final String[] participantNames;
    private boolean stakesChanged;
    private int owedTimer;
    private int phase = TableState.WAITING;
    private int timer;
    private int botTick;
    private BotLevel botLevel = BotLevel.NORMAL;
    private final StallGuard stall = new StallGuard();
    private final Bonuses bonuses = new Bonuses(new Random());
    private boolean bonusesOn;
    private int serveSide = -1;
    /** Plus gros retard de chaque camp resté à zéro, pour la « remontada ». */
    private final int[] worstGap = new int[2];
    private final int[] sparks = new int[HockeySim.MAX_PUCKS];
    /** Camp dont la moitié de table émet un signal de redstone, ou -1. */
    private int poweredTeam = -1;
    private int powerTicks;
    private boolean dirty;

    // ---- Client ----
    private final ClientTable client;

    public AirHockeyBlockEntity(BlockPos pos, BlockState state) {
        super(AirHockey.TABLE_ENTITY.get(), pos, state);
        spec = state.getBlock() instanceof AirHockeyTableBlock block ? block.spec() : TableSpec.DUEL;
        sim = new HockeySim(spec);
        seats = new UUID[spec.seats()];
        bots = new boolean[spec.seats()];
        acks = new int[spec.seats()];
        stakes = new Stakes(spec.seats());
        participants = new UUID[spec.seats()];
        participantNames = new String[spec.seats()];
        client = new ClientTable(spec);
    }

    private static SoundEvent sound(String name) {
        return SoundEvent.createVariableRangeEvent(AirHockey.id(name));
    }

    public TableSpec spec() {
        return spec;
    }

    public ClientTable client() {
        return client;
    }

    // ---- Géométrie ----

    public Direction facing() {
        return getBlockState().getValue(AirHockeyTableBlock.FACING);
    }

    /** Centre de la surface de jeu, en coordonnées du monde. */
    public Vec3 center() {
        Direction right = facing().getClockWise();
        return new Vec3(
                worldPosition.getX() + 0.5 + right.getStepX() * spec.centerOffset(),
                worldPosition.getY() + SURFACE_Y,
                worldPosition.getZ() + 0.5 + right.getStepZ() * spec.centerOffset());
    }

    public Vec3 toWorld(double x, double y, double height) {
        Direction f = facing();
        Direction r = f.getClockWise();
        return center().add(f.getStepX() * x + r.getStepX() * y, height, f.getStepZ() * x + r.getStepZ() * y);
    }

    // ---- Joueurs ----

    public void trySit(ServerPlayer player, Vec3 clicked) {
        if (seatOf(player) >= 0) return;
        Direction f = facing();
        Direction r = f.getClockWise();
        Vec3 c = center();
        double along = (clicked.x - c.x) * f.getStepX() + (clicked.z - c.z) * f.getStepZ();
        double across = (clicked.x - c.x) * r.getStepX() + (clicked.z - c.z) * r.getStepZ();

        // La place libre (ou tenue par un bot) la plus proche du clic, dans le camp visé.
        int seat = -1;
        for (int s = along < 0 ? 0 : 1; s < seats.length; s += 2) {
            if (seats[s] != null) continue;
            if (seat < 0 || Math.abs(spec.homeY(s) - across) < Math.abs(spec.homeY(seat) - across)) seat = s;
        }
        if (seat < 0) {
            player.sendOverlayMessage(Component.translatable("airhockey.seat_taken"));
            return;
        }

        if (stakedMatch()) {
            player.sendOverlayMessage(Component.translatable("airhockey.stake_running"));
            return;
        }

        boolean takesOver = spec.teamSize() > 1 && bots[seat] && phase != TableState.WAITING;
        bots[seat] = false;
        seats[seat] = player.getUUID();
        acks[seat] = 0;
        // À quatre, on remplace un bot sans interrompre la partie. En duel, on repart de zéro.
        if (!takesOver) backToWaiting();
        stakes.clearReady();
        stakesChanged = true;
        standAtEnd(player, seat);
        Awards.give(player, Awards.ROOT);
        MalletCollection.get(player.level().getServer()).welcome(player.level().getServer(), player.getUUID());
        Platform.INSTANCE.sendToPlayer(player, new SeatPayload(worldPosition, seat));
    }

    /** Place le joueur debout derrière son mallet, s'il y a la place. */
    private void standAtEnd(ServerPlayer player, int seat) {
        int side = TableSpec.team(seat);
        double end = spec.along() / 2.0 + 0.5;
        Vec3 spot = toWorld(side == 0 ? -end : end, spec.homeY(seat), -SURFACE_Y);
        AABB box = player.getBoundingBox().move(
                spot.x - player.getX(), spot.y - player.getY(), spot.z - player.getZ());
        boolean hasGround = !player.level().getBlockState(BlockPos.containing(spot.x, spot.y - 0.1, spot.z)).isAir();
        if (hasGround && player.level().noCollision(player, box)) {
            Direction look = side == 0 ? facing() : facing().getOpposite();
            player.connection.teleport(spot.x, spot.y, spot.z, look.toYRot(), 30);
        }
    }

    private int seatOf(ServerPlayer player) {
        for (int s = 0; s < seats.length; s++) {
            if (player.getUUID().equals(seats[s])) return s;
        }
        return -1;
    }

    private @Nullable ServerPlayer playerAt(ServerLevel level, int side) {
        UUID id = seats[side];
        if (id == null) return null;
        for (ServerPlayer player : level.players()) {
            if (player.getUUID().equals(id)) return player;
        }
        return null;
    }

    private void vacate(@Nullable ServerPlayer player, int seat) {
        if (liveMatch()) recordResult(seat, false);
        seats[seat] = null;
        if (player != null) {
            Platform.INSTANCE.sendToPlayer(player, new SeatPayload(worldPosition, -1));
        }
        if (stakedMatch() || (liveMatch() && ranked)) {
            // Partir en pleine partie, c'est perdre, et abandonner sa mise.
            if (hasHuman(TableSpec.team(seat))) bots[seat] = true;
            else winByForfeit(1 - TableSpec.team(seat));
            dirty = true;
            return;
        }
        if (stakes.any()) {
            stakes.refund(player, seat);
            stakes.clearReady();
            markStakesChanged();
        } else if (spec.teamSize() > 1 && occupied() && phase != TableState.WAITING) {
            // À quatre, un bot prend le relais pour ne pas gâcher la partie des autres.
            bots[seat] = true;
            dirty = true;
            return;
        }
        Arrays.fill(bots, false);
        backToWaiting();
    }

    // ---- Mises ----

    private boolean liveMatch() {
        return phase == TableState.PLAYING || phase == TableState.GOAL;
    }

    /** Partie en cours avec des objets en jeu. */
    private boolean stakedMatch() {
        return liveMatch() && stakes.any();
    }

    // ---- Classement ----

    private void startRanking(ServerLevel level) {
        ranked = !hasBots();
        for (int s = 0; s < seats.length; s++) {
            ServerPlayer player = playerAt(level, s);
            participants[s] = ranked ? seats[s] : null;
            participantNames[s] = player == null ? "" : player.getName().getString();
        }
    }

    /** Compte le match pour cette place, une seule fois, si elle est toujours tenue par le joueur du départ. */
    private void recordResult(int seat, boolean won) {
        UUID id = participants[seat];
        if (!ranked || id == null || !id.equals(seats[seat]) || !(getLevel() instanceof ServerLevel level)) return;
        participants[seat] = null;
        int team = TableSpec.team(seat);
        PlayerStats stats = Leaderboard.get(level.getServer())
                .record(id, participantNames[seat], spec.teamSize() > 1, won, scores[team], scores[1 - team]);
        ServerPlayer player = playerAt(level, seat);
        if (player != null && stats.streak() >= Awards.KING_STREAK) Awards.give(player, Awards.ARCADE_KING);
    }

    private void finishRanking(int winner) {
        for (int s = 0; s < seats.length; s++) recordResult(s, TableSpec.team(s) == winner);
        ranked = false;
    }

    private boolean hasHuman(int team) {
        for (int s = team; s < seats.length; s += 2) {
            if (seats[s] != null) return true;
        }
        return false;
    }

    private boolean hasBots() {
        for (boolean bot : bots) {
            if (bot) return true;
        }
        return false;
    }

    private boolean canChangeStakes() {
        return (phase == TableState.WAITING || phase == TableState.COUNTDOWN) && !hasBots();
    }

    private void markStakesChanged() {
        stakesChanged = true;
        setChanged();
    }

    // ---- Succès ----

    private void award(ServerLevel level, int team, String name) {
        for (int s = team; s < seats.length; s += 2) {
            ServerPlayer player = playerAt(level, s);
            if (player != null) Awards.give(player, name);
        }
    }

    /** Victoire jouée jusqu'au bout. Les exploits ne comptent pas contre des bots faciles. */
    private void awardVictory(ServerLevel level, int winner) {
        award(level, winner, Awards.FIRST_WIN);
        boolean onlyBots = !hasHuman(1 - winner);
        if (onlyBots && botLevel == BotLevel.HARD) award(level, winner, Awards.ROBOT_SLAYER);
        if (onlyBots && botLevel == BotLevel.EASY) return;
        MalletCollection mallets = MalletCollection.get(level.getServer());
        for (int s = winner; s < seats.length; s += 2) {
            if (seats[s] != null) mallets.addWin(seats[s]);
        }
        if (scores[1 - winner] == 0) award(level, winner, Awards.CLEAN_SHEET);
        if (worstGap[winner] >= Awards.COMEBACK_GAP) award(level, winner, Awards.COMEBACK);
    }

    private void winByForfeit(int team) {
        finishRanking(team);
        scores[team] = TableState.WIN_SCORE;
        payOut(team);
        bonuses.clear(sim);
        sim.placePuck(-1);
        enter(TableState.FINISHED, 0);
    }

    private void payOut(int team) {
        if (!stakes.any() || !(getLevel() instanceof ServerLevel level)) return;
        ServerPlayer[] players = new ServerPlayer[seats.length];
        for (int s = 0; s < seats.length; s++) players[s] = playerAt(level, s);
        stakes.payOut(team, players, seats);
        markStakesChanged();
    }

    /** Table détruite, par un joueur ou une explosion. */
    @Override
    public void preRemoveSideEffects(BlockPos pos, BlockState state) {
        super.preRemoveSideEffects(pos, state);
        if (getLevel() instanceof ServerLevel level) stakes.releaseAll(level, pos);
    }

    public boolean occupied() {
        for (UUID id : seats) {
            if (id != null) return true;
        }
        return false;
    }

    private void backToWaiting() {
        phase = TableState.WAITING;
        ranked = false;
        timer = 0;
        scores[0] = scores[1] = 0;
        worstGap[0] = worstGap[1] = 0;
        serveSide = -1;
        bonuses.clear(sim);
        sim.placePuck(-1);
        sim.resetMallets();
        dirty = true;
    }

    private boolean everyoneReady() {
        if (stakes.any() && (hasBots() || !stakes.everyoneReady())) return false;
        for (int s = 0; s < seats.length; s++) {
            if (seats[s] == null && !bots[s]) return false;
        }
        return true;
    }

    // ---- Paquets venant des clients ----

    private static @Nullable AirHockeyBlockEntity find(ServerPlayer player, BlockPos pos) {
        // La distance évite de charger des chunks lointains sur demande d'un client trafiqué.
        if (player.distanceToSqr(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5) > 32 * 32) return null;
        return player.level().getBlockEntity(pos) instanceof AirHockeyBlockEntity table ? table : null;
    }

    public static void onMallet(ServerPlayer player, MalletPayload payload) {
        AirHockeyBlockEntity table = find(player, payload.pos());
        int side = table == null ? -1 : table.seatOf(player);
        if (side < 0 || payload.seq() <= table.acks[side]) return;
        table.acks[side] = payload.seq();
        table.sim.setTarget(side, payload.x(), payload.y());
    }

    public static void onAction(ServerPlayer player, ActionPayload payload) {
        AirHockeyBlockEntity table = find(player, payload.pos());
        int side = table == null ? -1 : table.seatOf(player);
        if (side < 0) return;
        switch (payload.action()) {
            case ActionPayload.LEAVE -> table.vacate(player, side);
            case ActionPayload.PLAY_BOT -> {
                if (table.phase == TableState.WAITING && !table.stakes.any()) {
                    for (int s = 0; s < table.seats.length; s++) table.bots[s] = table.seats[s] == null;
                }
            }
            case ActionPayload.REMATCH -> {
                if (table.phase == TableState.FINISHED) table.backToWaiting();
            }
            case ActionPayload.NEXT_BOT_LEVEL -> {
                if (table.phase == TableState.WAITING || table.phase == TableState.FINISHED) {
                    table.botLevel = table.botLevel.next();
                    table.setChanged();
                }
            }
            case ActionPayload.TOGGLE_BONUSES -> {
                if (table.phase == TableState.WAITING || table.phase == TableState.FINISHED) {
                    table.bonusesOn = !table.bonusesOn;
                    table.setChanged();
                }
            }
            case ActionPayload.UNSTAKE -> {
                if (table.canChangeStakes() && table.stakes.has(side)) {
                    table.stakes.refund(player, side);
                    table.enter(TableState.WAITING, 0);
                    table.markStakesChanged();
                }
            }
            case ActionPayload.LEADERBOARD -> {
                Leaderboard board = Leaderboard.get(player.level().getServer());
                Platform.INSTANCE.sendToPlayer(player, board.payload(table.worldPosition, false, 10, player));
                Platform.INSTANCE.sendToPlayer(player, board.payload(table.worldPosition, true, 10, player));
            }
            case ActionPayload.NEXT_MALLET ->
                // En créatif, tous les mallets sont disponibles.
                MalletCollection.get(player.level().getServer()).nextStyle(player.getUUID(), player.isCreative());
            case ActionPayload.READY -> {
                if (table.phase == TableState.WAITING && table.stakes.any()) {
                    table.stakes.setReady(side);
                    table.stakesChanged = true;
                }
            }
            default -> {
                int slot = payload.action() - ActionPayload.STAKE_SLOT;
                if (table.canChangeStakes() && table.stakes.take(player, side, slot)) {
                    // Une nouvelle mise arrête le compte à rebours : les autres doivent l'accepter.
                    table.enter(TableState.WAITING, 0);
                    table.markStakesChanged();
                }
            }
        }
    }

    // ---- Sauvegarde : seuls les réglages et les objets misés survivent à un rechargement du monde ----

    @Override
    protected void saveAdditional(ValueOutput output) {
        super.saveAdditional(output);
        output.putInt("bot_level", botLevel.ordinal());
        output.putInt("bonuses", bonusesOn ? 1 : 0);
        stakes.save(output);
    }

    @Override
    protected void loadAdditional(ValueInput input) {
        super.loadAdditional(input);
        botLevel = BotLevel.byId(input.getIntOr("bot_level", BotLevel.NORMAL.ordinal()));
        bonusesOn = input.getIntOr("bonuses", 0) != 0;
        stakes.load(input);
    }

    // ---- Boucle de jeu ----

    public static void serverTick(Level level, BlockPos pos, BlockState state, AirHockeyBlockEntity table) {
        if (level instanceof ServerLevel serverLevel) table.tick(serverLevel);
    }

    private void tick(ServerLevel level) {
        Vec3 center = center();
        for (int s = 0; s < seats.length; s++) {
            if (seats[s] == null) continue;
            ServerPlayer player = playerAt(level, s);
            if (player == null || !player.isAlive()
                    || player.distanceToSqr(center.x, center.y, center.z) > MAX_PLAYER_DISTANCE * MAX_PLAYER_DISTANCE) {
                vacate(player, s);
            }
        }

        if (powerTicks > 0 && --powerTicks == 0) setPower(level, -1);

        if (++owedTimer >= 20) {
            owedTimer = 0;
            if (stakes.returnOwed(level, center.x, center.y, center.z)) setChanged();
        }

        boolean occupied = occupied();
        if (!occupied && !dirty) return;
        dirty = false;

        if (occupied) play(level);
        broadcast(level, center);
        if (stakesChanged) {
            stakesChanged = false;
            StakesPayload payload = new StakesPayload(worldPosition, stakes.copyItems(), stakes.readyBits());
            for (int s = 0; s < seats.length; s++) {
                ServerPlayer player = playerAt(level, s);
                if (player != null) Platform.INSTANCE.sendToPlayer(player, payload);
            }
        }
    }

    private void play(ServerLevel level) {
        if (phase == TableState.WAITING && everyoneReady()) enter(TableState.COUNTDOWN, 60);
        botTick++;
        for (int s = 0; s < seats.length; s++) {
            if (bots[s]) HockeyBot.think(sim, s, TICK, botTick, botLevel);
        }

        if (timer > 0) timer--;
        switch (phase) {
            case TableState.COUNTDOWN -> {
                if (timer % 20 == 19) playSound(level, BEEP, 0, 0, 0.6F, 1.0F);
                if (timer == 0) {
                    playSound(level, BEEP, 0, 0, 0.8F, 2.0F);
                    bonuses.clear(sim);
                    stall.reset();
                    startRanking(level);
                    enter(TableState.PLAYING, 0);
                }
            }
            case TableState.GOAL -> {
                if (timer == 0) {
                    if (scores[0] >= TableState.WIN_SCORE || scores[1] >= TableState.WIN_SCORE) {
                        playSound(level, WIN, 0, 0, 0.45F, 1.0F);
                        bonuses.clear(sim);
                        enter(TableState.FINISHED, 0);
                    } else {
                        enter(TableState.PLAYING, 0);
                    }
                    sim.placePuck(phase == TableState.FINISHED ? -1 : serveSide);
                    stall.reset();
                }
            }
            default -> {}
        }

        boolean playing = phase == TableState.PLAYING;
        sim.advance(TICK, playing);
        if (!playing) return;

        for (int p = 0; p < HockeySim.MAX_PUCKS; p++) puckEvents(level, p, sim.pucks[p]);
        if (phase != TableState.PLAYING) return;

        stall.tick(sim);
        if (bonusesOn) {
            boolean empty = bonuses.type == null;
            BonusType picked = bonuses.tick(sim);
            if (picked != null) {
                playSound(level, BONUS, bonuses.x, bonuses.y, 0.9F, 1.0F);
            } else if (empty && bonuses.type != null) {
                playSound(level, BONUS_APPEARS, bonuses.x, bonuses.y, 0.8F, 1.3F);
            }
        }
    }

    /** Sons, étincelles et buts d'un palet pour ce tick. */
    private void puckEvents(ServerLevel level, int p, HockeySim.Puck puck) {
        double hit = puck.hardestHit();
        if (hit > 7) sparks[p] = 6;
        else if (puck.wallHit > 4.5) sparks[p] = 3;
        if (hit > 0.25) {
            float power = (float) Math.min(1, hit / 6);
            playSound(level, HIT, puck.x, puck.y, 0.35F + 0.65F * power, 0.9F + 0.5F * power);
        }
        if (puck.wallHit > 0.25) {
            float power = (float) Math.min(1, puck.wallHit / 5);
            playSound(level, WALL, puck.x, puck.y, 0.2F + 0.5F * power, 1.2F + 0.4F * power);
        }
        if (puck.goalAgainst < 0 || phase != TableState.PLAYING) return;

        serveSide = puck.goalAgainst;
        int scorer = 1 - serveSide;
        scores[scorer]++;
        if (scores[serveSide] == 0) worstGap[serveSide] = Math.max(worstGap[serveSide], scores[scorer]);
        award(level, scorer, Awards.FIRST_GOAL);

        boolean won = scores[scorer] >= TableState.WIN_SCORE;
        celebrate(level);

        // Avec deux palets, le jeu continue tant qu'il en reste un, sauf si le match est gagné.
        if (sim.activePucks() == 0 || won) {
            for (HockeySim.Puck other : sim.pucks) other.active = false;
            bonuses.onGoal(sim);
            enter(TableState.GOAL, GOAL_TICKS);
            // Compté et payé tout de suite : partir pendant la célébration ne change plus rien.
            if (won) {
                awardVictory(level, scorer);
                finishRanking(scorer);
                payOut(scorer);
            }
        }
    }

    /** Son, particules et redstone du but que vient d'encaisser serveSide. */
    private void celebrate(ServerLevel level) {
        double x = serveSide == 0 ? -spec.halfLength() : spec.halfLength();
        playSound(level, GOAL, x, 0, 1.0F, 1.0F);
        GoalEffects.burst(level, getBlockState().getValue(AirHockeyTableBlock.SKIN), toWorld(x, 0, 0.25));
        setPower(level, 1 - serveSide);
    }

    /** Signal de redstone, coupé automatiquement au bout d'une seconde et demie. */
    private void setPower(ServerLevel level, int team) {
        powerTicks = team < 0 ? 0 : 30;
        if (poweredTeam == team) return;
        poweredTeam = team;
        if (getBlockState().getBlock() instanceof AirHockeyTableBlock block) {
            block.notifyNeighbours(level, worldPosition, getBlockState());
        }
    }

    /** Signal émis par la rangée « along » : la moitié du camp qui vient de marquer, plus la rangée du milieu. */
    int signalAt(int along) {
        if (poweredTeam < 0) return 0;
        int middle = spec.mainAlong();
        return along == middle || (along < middle) == (poweredTeam == 0) ? 15 : 0;
    }

    private void enter(int nextPhase, int ticks) {
        phase = nextPhase;
        timer = ticks;
    }

    private void playSound(ServerLevel level, SoundEvent event, double x, double y, float volume, float pitch) {
        Vec3 at = toWorld(x, y, 0);
        level.playSound(null, at.x, at.y, at.z, event, SoundSource.BLOCKS, volume, pitch);
    }

    private void broadcast(ServerLevel level, Vec3 center) {
        String[] names = new String[seats.length];
        int[] playerIds = new int[seats.length];
        float[] mallets = new float[seats.length * 2];
        int[] styles = new int[seats.length];
        int[] wins = new int[seats.length];
        MalletCollection collection = MalletCollection.get(level.getServer());
        for (int s = 0; s < seats.length; s++) {
            ServerPlayer player = playerAt(level, s);
            playerIds[s] = player != null ? player.getId() : -1;
            String name = player != null ? player.getName().getString() : bots[s] ? "Bot" : "";
            names[s] = name.length() > 32 ? name.substring(0, 32) : name;
            mallets[s * 2] = (float) sim.malletX[s];
            mallets[s * 2 + 1] = (float) sim.malletY[s];
            if (seats[s] != null) {
                styles[s] = collection.style(seats[s]).ordinal();
                wins[s] = collection.wins(seats[s]);
            }
        }
        float[] pucks = new float[HockeySim.MAX_PUCKS * 4];
        int[] lastTeams = new int[HockeySim.MAX_PUCKS];
        int active = 0;
        for (int p = 0; p < HockeySim.MAX_PUCKS; p++) {
            HockeySim.Puck puck = sim.pucks[p];
            pucks[p * 4] = (float) puck.x;
            pucks[p * 4 + 1] = (float) puck.y;
            pucks[p * 4 + 2] = (float) puck.vx;
            pucks[p * 4 + 3] = (float) puck.vy;
            lastTeams[p] = puck.lastTeam;
            if (puck.active) active |= 1 << p;
        }
        boolean bonusVisible = bonuses.type != null;
        TableState snapshot = new TableState(phase, timer, names, playerIds, scores.clone(), acks.clone(), mallets, pucks, active,
                lastTeams, sparks.clone(), botLevel.ordinal(), bonusesOn, bonusVisible ? bonuses.type.ordinal() : -1,
                (float) bonuses.x, (float) bonuses.y, bonuses.effects.clone(), styles, wins);
        Arrays.fill(sparks, 0);
        StatePayload payload = new StatePayload(worldPosition, snapshot);
        for (ServerPlayer player : level.players()) {
            if (player.distanceToSqr(center.x, center.y, center.z) < VIEW_DISTANCE * VIEW_DISTANCE) {
                Platform.INSTANCE.sendToPlayer(player, payload);
            }
        }
    }

    @Override
    public void setRemoved() {
        if (getLevel() instanceof ServerLevel level) {
            for (int s = 0; s < seats.length; s++) {
                ServerPlayer player = playerAt(level, s);
                seats[s] = null;
                if (player != null) Platform.INSTANCE.sendToPlayer(player, new SeatPayload(worldPosition, -1));
            }
        }
        super.setRemoved();
    }
}
