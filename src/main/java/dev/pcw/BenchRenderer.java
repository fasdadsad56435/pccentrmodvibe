package dev.pcw;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

public class BenchRenderer implements BlockEntityRenderer<BenchEntity> {
    // x, z, size, base height, top of the model (in model units)
    private static final float[][] AT = {
            {.40F, .25F, .17F, .15F, 3.5F}, {.38F, .59F, .56F, .17F, 3.5F}, {.60F, .27F, .34F, .15F, 5.5F}, {.85F, .75F, .24F, .14F, 1.5F},
            {.35F, .37F, .70F, .13F, 1F}, {.27F, .87F, .30F, .14F, 8F}, {.40F, .25F, .22F, .19F, 9F}, {.5F, .5F, 1F, .125F, 4F}};

    public BenchRenderer(BlockEntityRendererProvider.Context context) {}

    @Override
    public void render(BenchEntity bench, float partial, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        long now = bench.getLevel().getGameTime();
        float time = (now % 24000) + partial;
        boolean power = bench.tier[5] >= 0 && bench.cable[4];
        highlight(bench, pose, buffers);
        if (bench.dust) for (int n = 0; n < 24; n++) {
            // Fixed pseudo-random specks of dust over the whole case.
            draw(bench, PcWorkshop.MODELS.get(15).get(), .08F + (n * 37 % 85) / 100F, .24F, .08F + (n * 53 % 83) / 100F,
                    .03F + (n % 3) * .012F, n * 29, pose, buffers, light, overlay);
        }
        if (bench.paste && bench.tier[6] < 0 && bench.tier[0] >= 0) {
            draw(bench, PcWorkshop.MODELS.get(10).get(), AT[0][0], .19F, AT[0][1], .09F, 0, pose, buffers, light, overlay);
        }
        for (int i = 0; i < 8; i++) {
            if (bench.tier[i] < 0) continue;
            float[] a = AT[i];
            // A freshly installed part is lowered into place.
            float t = bench.installPart == i ? Math.min(1, (now - bench.installTime + partial) / 12) : 1;
            float lift = .6F * (1 - t) * (1 - t);
            float top = a[3] + a[4] / 16 * a[2] + lift;
            draw(bench, PcWorkshop.MODELS.get(i).get(), a[0], a[3] + lift, a[1], a[2], 0, pose, buffers, light, overlay);
            float spin = power ? time * 40 : 0;
            // Higher classes get a coloured strip; elite cycles RGB while powered.
            int grade = bench.tier[i];
            if (grade > 0) {
                int colour = grade == 1 ? 14 : grade == 2 ? 13 : 11 + (power ? (int) (time / 6) % 3 : 0);
                float edge = i == 7 ? .47F : a[2] * .3F;
                draw(bench, PcWorkshop.MODELS.get(colour).get(), a[0], i == 6 ? a[3] + lift + .02F : top, a[1] + edge, a[2] * .8F, 0,
                        pose, buffers, grade == 3 ? 0xF000F0 : light, overlay);
            }
            if (i == 6) draw(bench, PcWorkshop.MODELS.get(8).get(), a[0], top, a[1], a[2] * .9F, spin, pose, buffers, light, overlay);
            if (i == 1) for (int side = -1; side <= 1; side += 2) {
                draw(bench, PcWorkshop.MODELS.get(8).get(), a[0] + side * a[2] * .22F, top, a[1], a[2] * .36F, spin, pose, buffers, light, overlay);
            }
            float age = now - bench.turnTime + partial;
            for (int n = 0; n < bench.placed[i]; n++) {
                float x = a[0] + (n % 2 == 0 ? -.4F : .4F) * a[2];
                float z = a[1] + (n < 2 ? -.4F : .4F) * a[2] * (i == 1 ? .4F : 1);
                boolean tight = n < bench.tight[i];
                boolean turning = bench.turnPart == i && n == bench.tight[i] - 1 && age < 16;
                float done = turning ? age / 16 : 1;
                float y = top + (tight ? .06F * (1 - done) - .02F : .06F);
                draw(bench, PcWorkshop.SCREW.get(), x, y, z, .08F, turning ? age * 60 : 0, pose, buffers, light, overlay);
                if (turning) draw(bench, PcWorkshop.DRIVER.get(), x, y + .06F, z, .36F, age * 60, pose, buffers, light, overlay);
            }
            if (bench.cable[i]) {
                float[] psu = AT[5];
                for (int n = 0; n <= 24; n++) {
                    float f = n / 24F;
                    float sag = (float) Math.sin(f * Math.PI) * (.10F + i * .012F);
                    draw(bench, PcWorkshop.MODELS.get(9).get(), psu[0] + (a[0] - psu[0]) * f, .25F + sag,
                            psu[1] + (a[1] - psu[1]) * f, .07F, 0, pose, buffers, light, overlay);
                }
            }
        }
    }

    // Outlines where the thing in the player's hand goes: green if possible now, red if not yet.
    private void highlight(BenchEntity bench, PoseStack pose, MultiBufferSource buffers) {
        var player = Minecraft.getInstance().player;
        if (player == null || player.distanceToSqr(bench.getBlockPos().getCenter()) > 36) return;
        ItemStack held = player.getMainHandItem();
        int part = BenchEntity.partIndex(held);
        for (int i = 0; i < 8; i++) {
            boolean show, ok = true;
            if (part >= 0) {
                show = i == part && bench.tier[i] < 0;
                ok = bench.installError(i) == null;
            } else if (held.is(PcWorkshop.SCREW.get())) {
                show = bench.tier[i] >= 0 && bench.placed[i] < BenchEntity.SCREWS[i];
            } else if (held.is(PcWorkshop.CABLE.get())) {
                show = bench.tier[i] >= 0 && BenchEntity.needsCable(i) && !bench.cable[i];
                ok = bench.tier[5] >= 0;
            } else {
                show = held.is(PcWorkshop.PASTE.get()) && i == 0 && bench.tier[0] >= 0 && bench.tier[6] < 0 && !bench.paste;
            }
            if (!show) continue;
            float[] a = AT[i];
            float h = a[2] / 2;
            LevelRenderer.renderLineBox(pose, buffers.getBuffer(RenderType.lines()), a[0] - h, a[3], a[1] - h,
                    a[0] + h, a[3] + .12F, a[1] + h, ok ? 0F : 1F, ok ? 1F : 0F, 0F, 1F);
        }
    }

    private void draw(BenchEntity bench, Item item, float x, float y, float z, float size, float spin,
                      PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        pose.pushPose();
        pose.translate(x, y + size / 2, z);
        pose.mulPose(Axis.YP.rotationDegrees(spin));
        pose.scale(size, size, size);
        Minecraft.getInstance().getItemRenderer().renderStatic(new ItemStack(item), ItemDisplayContext.NONE, light, overlay, pose, buffers, bench.getLevel(), 0);
        pose.popPose();
    }
}
