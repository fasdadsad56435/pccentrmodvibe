package dev.pcw;

import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.registries.ForgeRegistries;

public class BenchEntity extends BlockEntity {
    // Order matches PCshop's PartType.
    static final int CPU = 0, GPU = 1, RAM = 2, SSD = 3, MOBO = 4, PSU = 5, COOLER = 6, CASE = 7;
    static final String[] TYPES = {"cpu", "gpu", "ram", "ssd", "mobo", "psu", "cooler", "case"};
    static final String[] NAMES = {"процессор", "видеокарта", "память", "накопитель", "материнская плата", "блок питания", "кулер", "корпус"};
    static final String[] GRADES = {"basic", "standard", "pro", "elite"};
    static final int[] SCREWS = {0, 1, 0, 1, 4, 2, 2, 0};

    final int[] tier = {-1, -1, -1, -1, -1, -1, -1, -1};
    final int[] placed = new int[8];
    final int[] tight = new int[8];
    final boolean[] cable = new boolean[8];
    boolean paste;
    long turnTime, installTime;
    int installPart = -1;
    int turnPart = -1;

    public BenchEntity(BlockPos pos, BlockState state) { super(PcWorkshop.BENCH_ENTITY.get(), pos, state); }

    static boolean needsCable(int i) { return i == MOBO || i == GPU || i == SSD; }
    private boolean has(int i) { return tier[i] >= 0; }
    private boolean fixed(int i) { return has(i) && tight[i] == SCREWS[i]; }

    static Item item(String id) { return ForgeRegistries.ITEMS.getValue(new ResourceLocation("pcshop", id)); }
    ItemStack part(int i) { return new ItemStack(item(TYPES[i] + "_" + GRADES[tier[i]])); }

    private static int[] zone(double x, double z) {
        if (x >= .30 && x < .50 && z >= .12 && z < .38) return new int[]{COOLER, CPU, MOBO};
        if (x >= .52 && x < .68 && z >= .08 && z < .46) return new int[]{RAM, MOBO};
        if (x >= .08 && x < .68 && z >= .50 && z < .68) return new int[]{GPU, MOBO};
        if (x < .70 && z < .75) return new int[]{MOBO};
        if (x < .55) return new int[]{PSU};
        if (z >= .50) return new int[]{SSD};
        return new int[]{CASE};
    }

    void interact(Player p, double x, double z) {
        ItemStack held = p.getMainHandItem();
        int[] zone = zone(x, z);
        if (held.isEmpty()) {
            if (p.isShiftKeyDown()) finish(p); else remove(p, zone);
        } else if (held.is(PcWorkshop.DRIVER.get())) {
            turn(p, zone, p.isShiftKeyDown());
        } else if (held.is(PcWorkshop.SCREW.get())) {
            for (int i : zone) if (has(i) && placed[i] < SCREWS[i]) {
                placed[i]++;
                use(p, held, SoundEvents.CHAIN_PLACE);
                say(p, "Винт вставлен, затяните отвёрткой");
                return;
            }
            say(p, "Здесь винт не нужен");
        } else if (held.is(PcWorkshop.CABLE.get())) {
            for (int i : zone) if (has(i) && needsCable(i) && !cable[i]) {
                if (!has(PSU)) { say(p, "Сначала установите блок питания"); return; }
                cable[i] = true;
                use(p, held, SoundEvents.TRIPWIRE_CLICK_ON);
                say(p, "Кабель подключён: " + NAMES[i]);
                return;
            }
            say(p, "Сюда кабель не подключается");
        } else if (held.is(PcWorkshop.PASTE.get())) {
            boolean onCpu = false;
            for (int i : zone) onCpu |= i == CPU;
            if (!onCpu || !has(CPU) || has(COOLER) || paste) { say(p, "Паста наносится один раз на открытый процессор"); return; }
            paste = true;
            use(p, held, SoundEvents.SLIME_BLOCK_PLACE);
            say(p, "Термопаста нанесена");
        } else if (held.is(item("computer"))) {
            load(p, held);
        } else {
            install(p, held, zone);
        }
    }

    static int partIndex(ItemStack stack) {
        String id = String.valueOf(ForgeRegistries.ITEMS.getKey(stack.getItem()));
        for (int i = 0; i < 8; i++) for (String g : GRADES) if (id.equals("pcshop:" + TYPES[i] + "_" + g)) return i;
        return -1;
    }

    String installError(int i) {
        if (has(i)) return "Слот уже занят";
        if (i != CASE && !has(CASE)) return "Сначала установите корпус";
        if ((i == CPU || i == RAM || i == GPU) && !fixed(MOBO)) return "Сначала прикрутите материнскую плату (4 винта)";
        if (i == COOLER && !has(CPU)) return "Сначала установите процессор";
        if (i == COOLER && !paste) return "Сначала нанесите термопасту на процессор";
        return null;
    }

    private void install(Player p, ItemStack held, int[] zone) {
        int i = partIndex(held);
        if (i < 0) { say(p, "Это не комплектующее PCshop"); return; }
        boolean here = i == CASE;
        for (int j : zone) here |= i == j;
        String error = installError(i);
        if (error == null && !here) error = "Не то место, смотрите на зелёный контур";
        if (error != null) { say(p, error); return; }
        String id = ForgeRegistries.ITEMS.getKey(held.getItem()).getPath();
        for (int g = 0; g < 4; g++) if (id.endsWith("_" + GRADES[g])) tier[i] = g;
        installPart = i;
        installTime = level.getGameTime();
        use(p, held, SoundEvents.ITEM_FRAME_ADD_ITEM);
        say(p, "Установлено: " + NAMES[i] + (SCREWS[i] > 0 ? ", нужно винтов: " + SCREWS[i] : ""));
    }

    private boolean blocked(int i) {
        if (i == CPU) return has(COOLER);
        if (i == MOBO) return has(CPU) || has(RAM) || has(GPU) || has(COOLER);
        if (i == PSU) return cable[MOBO] || cable[GPU] || cable[SSD];
        if (i == CASE) { for (int j = 0; j < CASE; j++) if (has(j)) return true; }
        return false;
    }

    private void turn(Player p, int[] zone, boolean unscrew) {
        for (int i : zone) {
            if (!has(i) || (unscrew ? placed[i] == 0 : tight[i] >= placed[i])) continue;
            if (unscrew) {
                if (blocked(i) || cable[i]) { say(p, "Сначала отключите кабели и снимите детали сверху"); return; }
                if (tight[i] == placed[i]) tight[i]--;
                placed[i]--;
                give(p, new ItemStack(PcWorkshop.SCREW.get()));
            } else {
                tight[i]++;
            }
            turnPart = i;
            turnTime = level.getGameTime();
            sound(SoundEvents.LEVER_CLICK);
            say(p, NAMES[i] + ": затянуто " + tight[i] + "/" + SCREWS[i]);
            changed();
            return;
        }
        say(p, unscrew ? "Тут нечего откручивать" : "Тут нечего закручивать");
    }

    private void remove(Player p, int[] zone) {
        for (int i : zone) {
            if (!has(i)) continue;
            if (cable[i]) {
                cable[i] = false;
                give(p, new ItemStack(PcWorkshop.CABLE.get()));
            } else if (placed[i] > 0) {
                say(p, "Сначала выкрутите винты (Shift + отвёртка)");
                return;
            } else if (blocked(i)) {
                say(p, "Сначала снимите зависящие детали");
                return;
            } else {
                give(p, part(i));
                tier[i] = -1;
                if (i == COOLER || i == CPU) paste = false;
            }
            sound(SoundEvents.ITEM_FRAME_REMOVE_ITEM);
            changed();
            return;
        }
    }

    // PCshop classes are reached by reflection, so the add-on builds without its jar.
    private void finish(Player p) {
        for (int i = 0; i < 8; i++) {
            if (!has(i)) { say(p, "Не хватает: " + NAMES[i]); return; }
            if (!fixed(i)) { say(p, "Не затянуты винты: " + NAMES[i]); return; }
            if (needsCable(i) && !cable[i]) { say(p, "Нет кабеля: " + NAMES[i]); return; }
        }
        try {
            Class<?> type = Class.forName("com.pcshop.part.PcBuild");
            Object build = type.getMethod("analyze", int[].class).invoke(null, (Object) tier.clone());
            if (!(boolean) type.getMethod("ok").invoke(build)) {
                for (Object e : (List<?>) type.getField("errors").get(build)) p.sendSystemMessage((Component) e);
                return;
            }
            ItemStack pc = (ItemStack) Class.forName("com.pcshop.part.ComputerItem").getMethod("create", type).invoke(null, build);
            clear();
            give(p, pc);
            sound(SoundEvents.PLAYER_LEVELUP);
            changed();
        } catch (ReflectiveOperationException e) {
            say(p, "Эта версия PCshop не поддерживается");
        }
    }

    private void load(Player p, ItemStack held) {
        for (int t : tier) if (t >= 0) { say(p, "Верстак занят"); return; }
        int[] saved = held.hasTag() ? held.getTag().getIntArray("tiers") : new int[0];
        if (saved.length != 8) { say(p, "У этого компьютера нет данных о деталях"); return; }
        for (int t : saved) if (t < 0 || t > 3) return;
        for (int i = 0; i < 8; i++) {
            tier[i] = saved[i];
            placed[i] = tight[i] = SCREWS[i];
            cable[i] = needsCable(i);
        }
        paste = true;
        held.shrink(1);
        sound(SoundEvents.ITEM_FRAME_ADD_ITEM);
        changed();
    }

    private void clear() {
        paste = false;
        for (int i = 0; i < 8; i++) { tier[i] = -1; placed[i] = tight[i] = 0; cable[i] = false; }
    }

    void dropAll() {
        for (int i = 0; i < 8; i++) {
            if (has(i)) Block.popResource(level, worldPosition, part(i));
            if (placed[i] > 0) Block.popResource(level, worldPosition, new ItemStack(PcWorkshop.SCREW.get(), placed[i]));
            if (cable[i]) Block.popResource(level, worldPosition, new ItemStack(PcWorkshop.CABLE.get()));
        }
        clear();
    }

    private void use(Player p, ItemStack held, SoundEvent s) {
        if (!p.getAbilities().instabuild) held.shrink(1);
        sound(s);
        changed();
    }
    private void give(Player p, ItemStack s) { if (!p.getInventory().add(s)) p.drop(s, false); }
    private void say(Player p, String s) { p.displayClientMessage(Component.literal(s), true); }
    private void sound(SoundEvent s) { level.playSound(null, worldPosition, s, SoundSource.BLOCKS, 0.8F, 1.2F); }
    private void changed() {
        setChanged();
        level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 3);
    }

    @Override protected void saveAdditional(CompoundTag t) {
        super.saveAdditional(t);
        t.putIntArray("tier", tier);
        t.putIntArray("placed", placed);
        t.putIntArray("tight", tight);
        int bits = 0;
        for (int i = 0; i < 8; i++) if (cable[i]) bits |= 1 << i;
        t.putInt("cable", bits);
        t.putBoolean("paste", paste);
        t.putLong("turnTime", turnTime);
        t.putLong("installTime", installTime);
        t.putInt("installPart", installPart);
        t.putInt("turnPart", turnPart);
    }

    @Override public void load(CompoundTag t) {
        super.load(t);
        copy(t.getIntArray("tier"), tier);
        copy(t.getIntArray("placed"), placed);
        copy(t.getIntArray("tight"), tight);
        for (int i = 0; i < 8; i++) cable[i] = (t.getInt("cable") & 1 << i) != 0;
        turnTime = t.getLong("turnTime");
        installTime = t.getLong("installTime");
        installPart = t.getInt("installPart");
        turnPart = t.getInt("turnPart");
        paste = t.getBoolean("paste");
    }

    private static void copy(int[] from, int[] to) { if (from.length == 8) System.arraycopy(from, 0, to, 0, 8); }
    @Override public CompoundTag getUpdateTag() { return saveWithoutMetadata(); }
    @Override public ClientboundBlockEntityDataPacket getUpdatePacket() { return ClientboundBlockEntityDataPacket.create(this); }
}
