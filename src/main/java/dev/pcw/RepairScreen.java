package dev.pcw;

import com.mojang.math.Axis;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

public class RepairScreen extends Screen {
    private static final int W = 240, H = 160, RADIUS = 20;
    private static final double TURNS = 3.0;
    private static final int[] COLORS = {0xFFEF4444, 0xFF3B82F6, 0xFF22C55E, 0xFFEAB308};

    private final RepairNet.Open data;
    private final double[] progress;
    private final boolean[] connected = new boolean[COLORS.length];
    private final List<Integer> order = new ArrayList<>();
    private int activeBolt = -1, activeCable = -1, closeTicks = -1;
    private double lastAngle = Double.NaN;

    private RepairScreen(RepairNet.Open data) {
        super(Component.literal(data.cable() ? "Подключите провода по цветам" : "Крутите по часовой стрелке"));
        this.data = data;
        progress = new double[data.placed()];
        for (int i = 0; i < Math.min(data.tight(), progress.length); i++) progress[i] = 1;
        for (int i = 0; i < COLORS.length; i++) order.add(i);
        shuffle();
    }

    static void open(RepairNet.Open data) { Minecraft.getInstance().setScreen(new RepairScreen(data)); }

    private void shuffle() {
        do {
            Collections.shuffle(order);
        } while (order.get(0) == 0 || order.get(1) == 1 || order.get(2) == 2 || order.get(3) == 3);
    }

    @Override
    protected void init() {
        addRenderableWidget(Button.builder(Component.literal("Сброс"), b -> reset())
                .bounds(width / 2 - 40, top() + H + 4, 80, 20).build());
    }

    private void reset() {
        if (closeTicks >= 0) return;
        activeBolt = activeCable = -1;
        if (data.cable()) {
            for (int i = 0; i < COLORS.length; i++) connected[i] = false;
            shuffle();
        } else {
            for (int i = 0; i < progress.length; i++) if (progress[i] < 1) progress[i] = 0;
        }
    }

    private int left() { return (width - W) / 2; }
    private int top() { return (height - H) / 2 - 8; }

    private int boltX(int i) {
        if (progress.length == 1) return left() + W / 2;
        return left() + (i % 2 == 0 ? 60 : 180);
    }

    private int boltY(int i) {
        if (progress.length <= 2) return top() + 85;
        return top() + (i < 2 ? 50 : 115);
    }

    private int socketY(int i) { return top() + 38 + i * 32; }

    @Override
    public void tick() {
        if (closeTicks > 0 && --closeTicks == 0) onClose();
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partial) {
        renderBackground(g);
        g.fill(left(), top(), left() + W, top() + H, 0xF0222730);
        g.drawCenteredString(font, title, width / 2, top() + 8, 0xFFFFFF);
        if (data.cable()) renderCables(g, mouseX, mouseY);
        else renderBolts(g);
        super.render(g, mouseX, mouseY, partial);
    }

    private void renderBolts(GuiGraphics g) {
        for (int i = 0; i < progress.length; i++) {
            int x = boltX(i), y = boltY(i);
            boolean done = progress[i] >= 1;
            circle(g, x, y, RADIUS + 3, 0xFF111419);
            float scale = (float) (1.0 - progress[i] * 0.25);
            g.pose().pushPose();
            g.pose().translate(x, y, 0);
            g.pose().scale(scale, scale, 1);
            g.pose().mulPose(Axis.ZP.rotation((float) (progress[i] * TURNS * Math.PI * 2)));
            circle(g, 0, 0, RADIUS, done ? 0xFF4ADE80 : 0xFFAAB2BF);
            g.fill(-13, -3, 13, 3, 0xFF374151);
            g.fill(-3, -13, 3, 13, 0xFF374151);
            g.pose().popPose();
            g.fill(x - 25, y + 26, x + 25, y + 30, 0xFF111419);
            g.fill(x - 25, y + 26, x - 25 + (int) (50 * progress[i]), y + 30, done ? 0xFF4ADE80 : 0xFF3B82F6);
        }
    }

    private void renderCables(GuiGraphics g, int mouseX, int mouseY) {
        int startX = left() + 30, endX = left() + W - 30;
        for (int i = 0; i < COLORS.length; i++) {
            if (connected[i]) cable(g, startX, socketY(i), endX, socketY(order.indexOf(i)), COLORS[i]);
        }
        if (activeCable >= 0) cable(g, startX, socketY(activeCable), mouseX, mouseY, COLORS[activeCable]);
        for (int i = 0; i < COLORS.length; i++) {
            circle(g, startX, socketY(i), 9, COLORS[i]);
            circle(g, startX, socketY(i), 4, connected[i] ? 0xFFFFFFFF : 0xFF111419);
            circle(g, endX, socketY(i), 9, COLORS[order.get(i)]);
            circle(g, endX, socketY(i), 4, connected[order.get(i)] ? 0xFFFFFFFF : 0xFF111419);
        }
    }

    private void cable(GuiGraphics g, int x1, int y1, int x2, int y2, int color) {
        double bend = Math.max(30, Math.abs(x2 - x1) * 0.5);
        for (int step = 0; step <= 200; step++) {
            double t = step / 200.0, u = 1 - t;
            double a = u * u * u, b = 3 * u * u * t, c = 3 * u * t * t, d = t * t * t;
            int x = (int) Math.round(a * x1 + b * (x1 + bend) + c * (x2 - bend) + d * x2);
            int y = (int) Math.round((a + b) * y1 + (c + d) * y2);
            g.fill(x - 2, y - 2, x + 2, y + 2, color);
        }
    }

    private void circle(GuiGraphics g, int x, int y, int radius, int color) {
        for (int dy = -radius; dy <= radius; dy++) {
            int dx = (int) Math.round(Math.sqrt(radius * radius - dy * dy));
            g.fill(x - dx, y + dy, x + dx + 1, y + dy + 1, color);
        }
    }

    private double angle(int bolt, double mouseX, double mouseY) {
        double dx = mouseX - boltX(bolt), dy = mouseY - boltY(bolt);
        return Math.hypot(dx, dy) < 4 ? Double.NaN : Math.atan2(dy, dx);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (super.mouseClicked(mouseX, mouseY, button)) return true;
        if (button != 0 || closeTicks >= 0) return false;
        if (data.cable()) {
            for (int i = 0; i < COLORS.length; i++) {
                if (!connected[i] && Math.hypot(mouseX - left() - 30, mouseY - socketY(i)) <= 11) {
                    activeCable = i;
                    return true;
                }
            }
        } else {
            for (int i = 0; i < progress.length; i++) {
                if (progress[i] < 1 && Math.hypot(mouseX - boltX(i), mouseY - boltY(i)) <= RADIUS + 8) {
                    activeBolt = i;
                    lastAngle = angle(i, mouseX, mouseY);
                    return true;
                }
            }
        }
        return false;
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
        if (button == 0 && activeBolt >= 0) {
            double current = angle(activeBolt, mouseX, mouseY);
            if (!Double.isNaN(current) && !Double.isNaN(lastAngle)) {
                double delta = current - lastAngle;
                if (delta > Math.PI) delta -= Math.PI * 2;
                if (delta < -Math.PI) delta += Math.PI * 2;
                progress[activeBolt] = Math.max(0, Math.min(1, progress[activeBolt] + delta / (Math.PI * 2 * TURNS)));
                if (progress[activeBolt] >= 1) {
                    activeBolt = -1;
                    send();
                    boolean all = true;
                    for (double value : progress) all &= value >= 1;
                    if (all) closeTicks = 15;
                }
            }
            lastAngle = current;
            return true;
        }
        return super.mouseDragged(mouseX, mouseY, button, dragX, dragY);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        if (button == 0) {
            if (activeCable >= 0) {
                int target = order.indexOf(activeCable);
                if (Math.hypot(mouseX - left() - W + 30, mouseY - socketY(target)) <= 13) {
                    connected[activeCable] = true;
                    boolean all = true;
                    for (boolean value : connected) all &= value;
                    if (all) {
                        send();
                        closeTicks = 15;
                    }
                }
            }
            activeBolt = activeCable = -1;
        }
        return super.mouseReleased(mouseX, mouseY, button);
    }

    private void send() {
        Catalog.CHANNEL.sendToServer(new RepairNet.Done(data.pos(), data.cable(), data.part()));
    }

    @Override public boolean isPauseScreen() { return false; }
}
