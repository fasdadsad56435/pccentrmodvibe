package dev.pcw;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;

public class BenchRenderer implements BlockEntityRenderer<BenchEntity> {
    // x, z, size, height for each part slot
    private static final float[][] AT = {
            {.40F, .25F, .18F, .24F}, {.38F, .59F, .40F, .24F}, {.60F, .27F, .28F, .24F}, {.85F, .75F, .24F, .21F},
            {.35F, .37F, .66F, .20F}, {.27F, .87F, .26F, .21F}, {.40F, .25F, .26F, .30F}, {.85F, .25F, .26F, .21F}};

    public BenchRenderer(BlockEntityRendererProvider.Context context) {}

    @Override
    public void render(BenchEntity bench, float partial, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        for (int i = 0; i < 8; i++) {
            if (bench.tier[i] < 0) continue;
            float[] a = AT[i];
            draw(bench, bench.part(i), a[0], a[3], a[1], a[2], 0, pose, buffers, light, overlay);
            float age = bench.getLevel().getGameTime() - bench.turnTime + partial;
            for (int n = 0; n < bench.placed[i]; n++) {
                boolean tight = n < bench.tight[i];
                boolean spinning = bench.turnPart == i && n == bench.tight[i] - 1 && age < 10;
                float height = a[3] + (tight ? .02F : .07F) + (spinning ? .05F * (1 - age / 10) : 0);
                float x = a[0] + (n % 2 == 0 ? -.4F : .4F) * a[2];
                float z = a[1] + (n < 2 ? -.4F : .4F) * a[2];
                draw(bench, new ItemStack(PcWorkshop.SCREW.get()), x, height, z, .08F, spinning ? age * 72 : 0, pose, buffers, light, overlay);
            }
            if (bench.cable[i]) {
                draw(bench, new ItemStack(PcWorkshop.CABLE.get()), (a[0] + AT[5][0]) / 2, .34F, (a[1] + AT[5][1]) / 2, .25F, 0, pose, buffers, light, overlay);
            }
        }
    }

    private void draw(BenchEntity bench, ItemStack stack, float x, float y, float z, float size, float spin,
                      PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        pose.pushPose();
        pose.translate(x, y, z);
        pose.mulPose(Axis.YP.rotationDegrees(spin));
        pose.mulPose(Axis.XP.rotationDegrees(90));
        pose.scale(size, size, size);
        Minecraft.getInstance().getItemRenderer().renderStatic(stack, ItemDisplayContext.FIXED, light, overlay, pose, buffers, bench.getLevel(), 0);
        pose.popPose();
    }
}
