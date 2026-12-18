package com.airhockey.block;

import com.airhockey.game.TableSpec;
import net.minecraft.world.level.block.state.properties.IntegerProperty;

/** Grande table de 5 x 3 blocs pour jouer à deux contre deux. */
public class DoublesTableBlock extends AirHockeyTableBlock {
    public static final IntegerProperty LONG_ALONG = IntegerProperty.create("along", 0, 4);
    public static final IntegerProperty LONG_ACROSS = IntegerProperty.create("across", 0, 2);

    public DoublesTableBlock(Properties properties) {
        super(properties);
    }

    @Override
    public TableSpec spec() {
        return TableSpec.DOUBLES;
    }

    @Override
    protected IntegerProperty along() {
        return LONG_ALONG;
    }

    @Override
    protected IntegerProperty across() {
        return LONG_ACROSS;
    }
}
