package dev.pcw;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

public class CatalogScreen extends Screen {
    private static final String[] TABS = {"Процессоры", "Видеокарты", "Память", "Накопители", "Платы", "Блоки питания", "Кулеры", "Корпуса", "Инструменты"};
    private int tab;

    private CatalogScreen() { super(Component.literal("Каталог деталей")); }

    static void open() { Minecraft.getInstance().setScreen(new CatalogScreen()); }

    private int first() { return tab * 4; }
    private int count() { return tab == 8 ? Catalog.SIZE - Catalog.TOOLS : 4; }

    @Override
    protected void init() {
        for (int i = 0; i < TABS.length; i++) {
            int index = i;
            Button b = Button.builder(Component.literal(TABS[i]), x -> { tab = index; rebuildWidgets(); })
                    .bounds(width / 2 - 155, 30 + i * 20, 90, 18).build();
            b.active = i != tab;
            addRenderableWidget(b);
        }
        for (int i = 0; i < count(); i++) {
            int id = first() + i;
            String label = Catalog.stack(id).getHoverName().getString() + " (" + Catalog.price(id) + ")";
            addRenderableWidget(Button.builder(Component.literal(label), x -> Catalog.CHANNEL.sendToServer(new Catalog.Buy(id)))
                    .bounds(width / 2 - 35, 30 + i * 22, 195, 20).build());
        }
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partial) {
        renderBackground(g);
        g.drawCenteredString(font, "Каталог деталей: цена в изумрудах, в креативе бесплатно", width / 2, 14, 0xFFFFFF);
        for (int i = 0; i < count(); i++) g.renderItem(Catalog.stack(first() + i), width / 2 - 56, 32 + i * 22);
        super.render(g, mouseX, mouseY, partial);
    }

    @Override public boolean isPauseScreen() { return false; }
}
