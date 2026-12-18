package com.airhockey.block;

import com.airhockey.AirHockey;
import com.airhockey.game.PlayerStats;
import com.airhockey.net.LeaderboardPayload;
import com.airhockey.platform.Platform;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

/** Contenu du panneau : le serveur envoie le top 5 aux joueurs proches toutes les deux secondes. */
public class ScoreboardBlockEntity extends BlockEntity {
    public static final int ROWS = 5;
    private static final int REFRESH = 40;
    private static final double VIEW_DISTANCE = 48;

    private boolean doubles;
    private int timer = REFRESH;

    // ---- Client ----
    private List<PlayerStats> rows = List.of();

    public ScoreboardBlockEntity(BlockPos pos, BlockState state) {
        super(AirHockey.SCOREBOARD_ENTITY.get(), pos, state);
    }

    void toggleMode() {
        doubles = !doubles;
        timer = REFRESH;
        setChanged();
    }

    public static void serverTick(Level level, BlockPos pos, BlockState state, ScoreboardBlockEntity board) {
        if (++board.timer < REFRESH || !(level instanceof ServerLevel serverLevel)) return;
        board.timer = 0;
        Leaderboard leaderboard = Leaderboard.get(serverLevel.getServer());
        for (ServerPlayer player : serverLevel.players()) {
            if (player.distanceToSqr(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5) > VIEW_DISTANCE * VIEW_DISTANCE) continue;
            Platform.INSTANCE.sendToPlayer(player, leaderboard.payload(pos, board.doubles, ROWS, player));
        }
    }

    public void receive(LeaderboardPayload payload) {
        doubles = payload.doubles();
        rows = payload.rows();
    }

    public boolean doubles() {
        return doubles;
    }

    public List<PlayerStats> rows() {
        return rows;
    }

    @Override
    protected void saveAdditional(ValueOutput output) {
        super.saveAdditional(output);
        output.putInt("doubles", doubles ? 1 : 0);
    }

    @Override
    protected void loadAdditional(ValueInput input) {
        super.loadAdditional(input);
        doubles = input.getIntOr("doubles", 0) != 0;
    }
}
