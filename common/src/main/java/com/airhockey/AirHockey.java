package com.airhockey;

import com.airhockey.block.AirHockeyBlockEntity;
import com.airhockey.block.ScoreboardBlockEntity;
import java.util.function.Supplier;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.sounds.BlockSoundSets;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Point commun aux deux loaders. Chaque loader remplit TABLE_ENTITY et SCOREBOARD_ENTITY à l'enregistrement. */
public final class AirHockey {
    public static final String MOD_ID = "airhockey";
    public static final Logger LOG = LoggerFactory.getLogger("Air Hockey");
    public static final String TABLE_ID = "air_hockey_table";
    public static final String DOUBLES_ID = "air_hockey_table_doubles";
    public static final String SCOREBOARD_ID = "scoreboard";

    public static Supplier<BlockEntityType<AirHockeyBlockEntity>> TABLE_ENTITY;
    public static Supplier<BlockEntityType<ScoreboardBlockEntity>> SCOREBOARD_ENTITY;

    private AirHockey() {}

    public static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath(MOD_ID, path);
    }

    public static BlockBehaviour.Properties tableProperties(BlockBehaviour.Properties properties) {
        return properties.mapColor(MapColor.SNOW).strength(2.0F, 3.0F).sound(BlockSoundSets.WOOD).noOcclusion();
    }
}
