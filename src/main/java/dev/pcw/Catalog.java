package dev.pcw;

import java.util.Optional;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.simple.SimpleChannel;

public final class Catalog {
    record Buy(int id) {}

    static final int TOOLS = 32, SIZE = 39, DEPOSIT = 24;
    private static final int[] PRICES = {1, 3, 6, 10};
    static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(
            new ResourceLocation(PcWorkshop.ID, "main"), () -> "1", "1"::equals, "1"::equals);

    static void register() {
        CHANNEL.registerMessage(0, Buy.class, (m, b) -> b.writeVarInt(m.id()), b -> new Buy(b.readVarInt()), (m, ctx) -> {
            ctx.get().enqueueWork(() -> buy(ctx.get().getSender(), m.id()));
            ctx.get().setPacketHandled(true);
        }, Optional.of(NetworkDirection.PLAY_TO_SERVER));
    }

    static ItemStack stack(int id) {
        if (id < TOOLS) return new ItemStack(BenchEntity.item(BenchEntity.TYPES[id / 4] + "_" + BenchEntity.GRADES[id % 4]));
        return switch (id - TOOLS) {
            case 0 -> new ItemStack(PcWorkshop.DRIVER.get());
            case 1 -> new ItemStack(PcWorkshop.SCREW.get(), 8);
            case 2 -> new ItemStack(PcWorkshop.CABLE.get());
            case 3 -> new ItemStack(PcWorkshop.PASTE.get());
            case 4 -> new ItemStack(PcWorkshop.BENCH_ITEM.get());
            case 5 -> new ItemStack(PcWorkshop.ORDER.get());
            default -> new ItemStack(PcWorkshop.DUSTER.get());
        };
    }

    static int price(int id) {
        if (id < TOOLS) return PRICES[id % 4];
        return id == TOOLS + 5 ? DEPOSIT : 1;
    }

    private static void buy(ServerPlayer p, int id) {
        if (p == null || id < 0 || id >= SIZE || !p.getMainHandItem().is(PcWorkshop.CATALOG.get())) return;
        if (!p.getAbilities().instabuild) {
            if (p.getInventory().countItem(Items.EMERALD) < price(id)) {
                p.displayClientMessage(Component.literal("Не хватает изумрудов: нужно " + price(id)), true);
                return;
            }
            ContainerHelper.clearOrCountMatchingItems(p.getInventory(), s -> s.is(Items.EMERALD), price(id), false);
        }
        ItemStack s = stack(id);
        if (!p.getInventory().add(s)) p.drop(s, false);
    }
}
