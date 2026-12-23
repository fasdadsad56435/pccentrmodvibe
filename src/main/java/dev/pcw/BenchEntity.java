package dev.pcw;

import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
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
    boolean paste, order, dust;
    int broken = -1;
    private int[] original = new int[8];
    private static final String[] SYMPTOMS = {"перегревается и зависает (процессор или кулер)", "нет изображения (видеокарта или память)",
            "нет изображения (видеокарта или память)", "система не загружается (накопитель)", "не включается (плата или блок питания)",
            "не включается (плата или блок питания)", "перегревается и зависает (процессор или кулер)"};
    long turnTime, installTime;
    int installPart = -1;
    int turnPart = -1;

    public BenchEntity(BlockPos pos, BlockState state) { super(PcWorkshop.BENCH_ENTITY.get(), pos, state); }

    static boolean needsCable(int i) { return i == MOBO || i == GPU || i == SSD; }
    private boolean has(int i) { return tier[i] >= 0; }
    private boolean fixed(int i) { return has(i) && tight[i] == SCREWS[i]; }

    static Item item(String id) { return ForgeRegistries.ITEMS.getValue(new ResourceLocation("pcshop", id)); }
    ItemStack part(int i) {
        ItemStack stack = new ItemStack(item(TYPES[i] + "_" + GRADES[tier[i]]));
        if (broken == i) stack.getOrCreateTag().putBoolean("broken", true);
        return stack;
    }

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
            if (p.isShiftKeyDown()) finish(p, false); else remove(p, zone);
        } else if (held.is(PcWorkshop.DUSTER.get())) {
            if (!dust) { say(p, "Здесь чисто"); return; }
            dust = false;
            sound(SoundEvents.FIRE_EXTINGUISH);
            ((net.minecraft.server.level.ServerLevel) level).sendParticles(net.minecraft.core.particles.ParticleTypes.CLOUD,
                    worldPosition.getX() + .5, worldPosition.getY() + .4, worldPosition.getZ() + .5, 20, .25, .05, .25, .02);
            say(p, "Пыль убрана");
            changed();
        } else if (held.is(PcWorkshop.CATALOG.get())) {
            p.sendSystemMessage(Component.literal(nextStep()));
        } else if (held.is(PcWorkshop.ORDER.get())) {
            startOrder(p, held);
        } else if (held.is(net.minecraft.world.item.Items.EMERALD)) {
            finish(p, true);
        } else if (held.is(PcWorkshop.DRIVER.get())) {
            if (p.isShiftKeyDown()) unscrew(p, zone); else startBolts(p, zone);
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
                RepairNet.open((ServerPlayer) p, new RepairNet.Open(worldPosition, true, i, 0, 0));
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
        } else if (held.is(item("computer")) || held.getTagElement("BlockEntityTag") != null) {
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
        if (held.hasTag() && held.getTag().getBoolean("broken")) broken = i;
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

    private void startBolts(Player p, int[] zone) {
        for (int i : zone) {
            if (!has(i) || tight[i] >= placed[i]) continue;
            RepairNet.open((ServerPlayer) p, new RepairNet.Open(worldPosition, false, i, placed[i], tight[i]));
            return;
        }
        say(p, "Тут нечего закручивать");
    }

    void finishGame(Player p, boolean wire, int i) {
        ItemStack held = p.getMainHandItem();
        if (wire) {
            if (!held.is(PcWorkshop.CABLE.get()) || !has(i) || !has(PSU) || !needsCable(i) || cable[i]) return;
            cable[i] = true;
            use(p, held, SoundEvents.TRIPWIRE_CLICK_ON);
            say(p, "Кабель подключён: " + NAMES[i]);
            return;
        }
        if (!held.is(PcWorkshop.DRIVER.get()) || !has(i) || tight[i] >= placed[i]) return;
        tight[i]++;
        turnPart = i;
        turnTime = level.getGameTime();
        sound(SoundEvents.LEVER_CLICK);
        say(p, NAMES[i] + ": затянуто " + tight[i] + "/" + SCREWS[i]);
        changed();
    }

    private void unscrew(Player p, int[] zone) {
        for (int i : zone) {
            if (!has(i) || placed[i] == 0) continue;
            if (blocked(i) || cable[i]) { say(p, "Сначала отключите кабели и снимите детали сверху"); return; }
            if (tight[i] == placed[i]) tight[i]--;
            placed[i]--;
            give(p, new ItemStack(PcWorkshop.SCREW.get()));
            turnPart = i;
            turnTime = level.getGameTime();
            sound(SoundEvents.LEVER_CLICK);
            say(p, NAMES[i] + ": затянуто " + tight[i] + "/" + SCREWS[i]);
            changed();
            return;
        }
        say(p, "Тут нечего откручивать");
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
                if (broken == i) broken = -1;
                tier[i] = -1;
                if (i == COOLER || i == CPU) paste = false;
            }
            sound(SoundEvents.ITEM_FRAME_REMOVE_ITEM);
            changed();
            return;
        }
    }

    // PCshop classes are reached by reflection, so the add-on builds without its jar.
    private String nextStep() {
        if (order && broken >= 0 && has(broken)) return "Найдите неисправность: компьютер " + SYMPTOMS[broken];
        for (int i : new int[]{CASE, MOBO, CPU, COOLER, RAM, PSU, GPU, SSD}) {
            if (!has(i)) return i == COOLER && !paste ? "Нанесите термопасту на процессор" : "Установите: " + NAMES[i];
            if (placed[i] < SCREWS[i]) return "Вставьте винты: " + NAMES[i];
            if (tight[i] < SCREWS[i]) return "Затяните винты отвёрткой: " + NAMES[i];
        }
        for (int i : new int[]{MOBO, GPU, SSD}) if (!cable[i]) return "Подключите кабель: " + NAMES[i];
        return dust ? "Продуйте компьютер от пыли" : "Готово: нажмите Shift + ПКМ пустой рукой";
    }

    private void startOrder(Player p, ItemStack held) {
        for (int t : tier) if (t >= 0) { say(p, "Верстак занят"); return; }
        for (int i = 0; i < 8; i++) {
            tier[i] = original[i] = level.random.nextInt(2);
            placed[i] = tight[i] = SCREWS[i];
            cable[i] = needsCable(i);
        }
        paste = order = dust = true;
        broken = level.random.nextInt(7);
        held.shrink(1);
        sound(SoundEvents.VILLAGER_TRADE);
        changed();
        p.sendSystemMessage(Component.literal("Заказ: компьютер " + SYMPTOMS[broken] + ". Замените сломанную деталь и нажмите Shift + ПКМ пустой рукой."));
    }

    private void finish(Player p, boolean sale) {
        if (broken >= 0 && has(broken)) { say(p, "Неисправность: компьютер " + SYMPTOMS[broken]); return; }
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
            if (order) {
                if (dust) { say(p, "Клиент не примет пыльный компьютер: продуйте его баллончиком"); return; }
                for (int i = 0; i < 8; i++) if (tier[i] < original[i]) { say(p, "Клиент не примет деталь хуже прежней: " + NAMES[i]); return; }
                clear();
                give(p, new ItemStack(net.minecraft.world.item.Items.EMERALD, Catalog.DEPOSIT + 8));
                sound(SoundEvents.PLAYER_LEVELUP);
                changed();
                say(p, "Заказ выполнен: залог возвращён, награда 8 изумрудов");
                return;
            }
            ItemStack pc = sale
                    ? (ItemStack) Class.forName("com.pcshop.part.ComputerItem").getMethod("create", type).invoke(null, build)
                    : working();
            clear();
            give(p, pc);
            sound(SoundEvents.PLAYER_LEVELUP);
            changed();
        } catch (ReflectiveOperationException e) {
            say(p, "Эта версия PCshop не поддерживается");
        }
    }

    private static final String[] BLOCKS = {"computer_mini", "computer_mid", "computer_white", "computer_full"};

    // A PCshop computer block item that carries the installed parts; placing it restores them.
    private ItemStack working() {
        ListTag list = new ListTag();
        for (int i = 0; i < 8; i++) {
            CompoundTag slot = part(i).save(new CompoundTag());
            slot.putByte("Slot", (byte) i);
            list.add(slot);
        }
        ItemStack pc = new ItemStack(item(BLOCKS[tier[CASE]]));
        CompoundTag data = new CompoundTag();
        data.put("Parts", list);
        pc.addTagElement("BlockEntityTag", data);
        return pc.setHoverName(Component.literal("Собранный компьютер"));
    }

    private static int[] savedTiers(ItemStack held) {
        CompoundTag data = held.getTagElement("BlockEntityTag");
        if (data == null) return held.hasTag() ? held.getTag().getIntArray("tiers") : new int[0];
        int[] result = {-1, -1, -1, -1, -1, -1, -1, -1};
        for (net.minecraft.nbt.Tag entry : data.getList("Parts", 10)) {
            CompoundTag c = (CompoundTag) entry;
            int i = c.getByte("Slot");
            ItemStack stack = ItemStack.of(c);
            if (i < 0 || i > 7 || partIndex(stack) != i) continue;
            for (int g = 0; g < 4; g++) if (stack.is(item(TYPES[i] + "_" + GRADES[g]))) result[i] = g;
        }
        return result;
    }

    private void load(Player p, ItemStack held) {
        for (int t : tier) if (t >= 0) { say(p, "Верстак занят"); return; }
        int[] saved = savedTiers(held);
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
        paste = order = dust = false;
        broken = -1;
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
        t.putBoolean("order", order);
        t.putBoolean("dust", dust);
        t.putInt("broken", broken + 1);
        t.putIntArray("original", original);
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
        order = t.getBoolean("order");
        dust = t.getBoolean("dust");
        broken = t.getInt("broken") - 1;
        copy(t.getIntArray("original"), original);
    }

    private static void copy(int[] from, int[] to) { if (from.length == 8) System.arraycopy(from, 0, to, 0, 8); }
    @Override public CompoundTag getUpdateTag() { return saveWithoutMetadata(); }
    @Override public ClientboundBlockEntityDataPacket getUpdatePacket() { return ClientboundBlockEntityDataPacket.create(this); }
}
