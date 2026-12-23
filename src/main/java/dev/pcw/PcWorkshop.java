package dev.pcw;

import net.minecraft.world.item.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.event.BuildCreativeModeTabContentsEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.fml.loading.FMLEnvironment;
import net.minecraftforge.registries.*;

@Mod(PcWorkshop.ID)
public class PcWorkshop {
    public static final String ID = "pcworkshop";
    static final DeferredRegister<Block> BLOCKS = DeferredRegister.create(ForgeRegistries.BLOCKS, ID);
    static final DeferredRegister<Item> ITEMS = DeferredRegister.create(ForgeRegistries.ITEMS, ID);
    static final DeferredRegister<BlockEntityType<?>> ENTITIES = DeferredRegister.create(ForgeRegistries.BLOCK_ENTITY_TYPES, ID);

    public static final RegistryObject<Block> BENCH = BLOCKS.register("bench",
            () -> new BenchBlock(BlockBehaviour.Properties.copy(Blocks.IRON_BLOCK).noOcclusion()));
    public static final RegistryObject<Item> BENCH_ITEM = ITEMS.register("bench",
            () -> new BlockItem(BENCH.get(), new Item.Properties()));
    public static final RegistryObject<Item> SCREW = ITEMS.register("screw", () -> new Item(new Item.Properties()));
    public static final RegistryObject<Item> CABLE = ITEMS.register("cable", () -> new Item(new Item.Properties()));
    public static final RegistryObject<Item> PASTE = ITEMS.register("paste", () -> new Item(new Item.Properties()));
    public static final RegistryObject<Item> CATALOG = ITEMS.register("catalog", CatalogItem::new);
    public static final RegistryObject<Item> ORDER = ITEMS.register("order", () -> new Item(new Item.Properties().stacksTo(1)));
    public static final RegistryObject<Item> DUSTER = ITEMS.register("duster", () -> new Item(new Item.Properties().stacksTo(1)));
    public static final RegistryObject<Item> DRIVER = ITEMS.register("screwdriver", ScrewdriverItem::new);
    public static final RegistryObject<BlockEntityType<BenchEntity>> BENCH_ENTITY = ENTITIES.register("bench",
            () -> BlockEntityType.Builder.of(BenchEntity::new, BENCH.get()).build(null));

    static final String[] MODEL_NAMES = {"cpu", "gpu", "ram", "ssd", "mobo", "psu", "cooler", "case", "fan", "wire", "blob", "red", "green", "blue", "white", "dust"};
    static final java.util.List<RegistryObject<Item>> MODELS = java.util.Arrays.stream(MODEL_NAMES)
            .map(n -> ITEMS.register("m_" + n, () -> new Item(new Item.Properties()))).toList();

    public PcWorkshop() {
        IEventBus bus = FMLJavaModLoadingContext.get().getModEventBus();
        Catalog.register();
        RepairNet.register();
        BLOCKS.register(bus);
        ITEMS.register(bus);
        ENTITIES.register(bus);
        bus.addListener((BuildCreativeModeTabContentsEvent e) -> {
            if (e.getTabKey() == CreativeModeTabs.TOOLS_AND_UTILITIES) {
                e.accept(BENCH_ITEM.get());
                e.accept(DRIVER.get());
                e.accept(SCREW.get());
                e.accept(CABLE.get());
                e.accept(PASTE.get());
                e.accept(CATALOG.get());
                e.accept(ORDER.get());
                e.accept(DUSTER.get());
            }
        });
        if (FMLEnvironment.dist == Dist.CLIENT) {
            bus.addListener((EntityRenderersEvent.RegisterRenderers e) ->
                    e.registerBlockEntityRenderer(BENCH_ENTITY.get(), BenchRenderer::new));
        }
    }
}
