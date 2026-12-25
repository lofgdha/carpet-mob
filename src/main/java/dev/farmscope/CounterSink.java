package dev.farmscope;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.HopperBlock;
import net.minecraft.world.level.block.entity.HopperBlockEntity;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.TransferPreconditions;
import net.neoforged.neoforge.transfer.item.ItemResource;
import net.neoforged.neoforge.transfer.transaction.SnapshotJournal;
import net.neoforged.neoforge.transfer.transaction.TransactionContext;
import org.jspecify.annotations.Nullable;

/** Accepts any item, destroys it and counts it. Only counts once the transfer is really committed. */
final class CounterSink implements ResourceHandler<ItemResource> {
    private record Pending(Item item, int amount) {}

    private final ServerLevel level;
    private final BlockPos pos;
    private final @Nullable Direction side;
    private final HopperCounter counter;
    private List<Pending> pending = new ArrayList<>();

    private final SnapshotJournal<List<Pending>> journal = new SnapshotJournal<>() {
        @Override
        protected List<Pending> createSnapshot() {
            return new ArrayList<>(pending);
        }

        @Override
        protected void revertToSnapshot(List<Pending> snapshot) {
            pending = snapshot;
        }

        @Override
        protected void onRootCommit(List<Pending> originalState) {
            for (Pending entry : pending) {
                counter.add(level.getServer(), entry.item(), entry.amount());
            }
            pending = new ArrayList<>();
            drainHopper();
        }
    };

    CounterSink(ServerLevel level, BlockPos pos, @Nullable Direction side, HopperCounter counter) {
        this.level = level;
        this.pos = pos;
        this.side = side;
        this.counter = counter;
    }

    /**
     * A hopper moves one item per 8 ticks (9000/h), which would cap the measurement.
     * Like Carpet, swallow everything it holds once it has started pushing.
     */
    private void drainHopper() {
        if (side == null || !(level.getBlockEntity(pos.relative(side)) instanceof HopperBlockEntity hopper)
                || hopper.getBlockState().getValue(HopperBlock.FACING) != side.getOpposite()) {
            return;
        }
        for (int slot = 0; slot < hopper.getContainerSize(); slot++) {
            ItemStack stack = hopper.getItem(slot);
            if (!stack.isEmpty()) {
                counter.add(level.getServer(), stack.getItem(), stack.getCount());
                hopper.setItem(slot, ItemStack.EMPTY);
            }
        }
        hopper.setChanged();
    }

    @Override
    public int size() {
        return 1;
    }

    @Override
    public ItemResource getResource(int index) {
        return ItemResource.EMPTY;
    }

    @Override
    public long getAmountAsLong(int index) {
        return 0;
    }

    @Override
    public long getCapacityAsLong(int index, ItemResource resource) {
        return Integer.MAX_VALUE;
    }

    @Override
    public boolean isValid(int index, ItemResource resource) {
        return Config.HOPPER_COUNTERS.get();
    }

    @Override
    public int insert(int index, ItemResource resource, int amount, TransactionContext transaction) {
        TransferPreconditions.checkNonEmptyNonNegative(resource, amount);
        if (amount == 0 || !Config.HOPPER_COUNTERS.get()) {
            return 0;
        }
        journal.updateSnapshots(transaction);
        pending.add(new Pending(resource.getItem(), amount));
        return amount;
    }

    @Override
    public int extract(int index, ItemResource resource, int amount, TransactionContext transaction) {
        return 0;
    }
}
