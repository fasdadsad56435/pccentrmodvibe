package dev.pcw;

import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.PacketDistributor;

public final class RepairNet {
    record Open(BlockPos pos, boolean cable, int part, int placed, int tight) {}
    record Done(BlockPos pos, boolean cable, int part) {}

    static void register() {
        Catalog.CHANNEL.registerMessage(1, Open.class, (m, b) -> {
            b.writeBlockPos(m.pos());
            b.writeBoolean(m.cable());
            b.writeVarInt(m.part());
            b.writeVarInt(m.placed());
            b.writeVarInt(m.tight());
        }, b -> new Open(b.readBlockPos(), b.readBoolean(), b.readVarInt(), b.readVarInt(), b.readVarInt()), (m, ctx) -> {
            ctx.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> RepairScreen.open(m)));
            ctx.get().setPacketHandled(true);
        }, Optional.of(NetworkDirection.PLAY_TO_CLIENT));

        Catalog.CHANNEL.registerMessage(2, Done.class, (m, b) -> {
            b.writeBlockPos(m.pos());
            b.writeBoolean(m.cable());
            b.writeVarInt(m.part());
        }, b -> new Done(b.readBlockPos(), b.readBoolean(), b.readVarInt()), (m, ctx) -> {
            ctx.get().enqueueWork(() -> done(ctx.get().getSender(), m));
            ctx.get().setPacketHandled(true);
        }, Optional.of(NetworkDirection.PLAY_TO_SERVER));
    }

    static void open(ServerPlayer player, Open message) {
        Catalog.CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), message);
    }

    private static void done(ServerPlayer p, Done m) {
        if (p == null || m.part() < 0 || m.part() > 7 || !p.level().isLoaded(m.pos())) return;
        if (p.distanceToSqr(m.pos().getX() + .5, m.pos().getY() + .5, m.pos().getZ() + .5) > 64) return;
        if (p.level().getBlockEntity(m.pos()) instanceof BenchEntity bench) bench.finishGame(p, m.cable(), m.part());
    }
}
