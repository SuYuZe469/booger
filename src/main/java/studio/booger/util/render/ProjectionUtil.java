package studio.booger.util.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import studio.booger.features.modules.render.CameraModule;
import studio.booger.util.traits.Util;
import net.minecraft.client.Camera;
import net.minecraft.client.entity.ClientAvatarState;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.joml.Vector4f;

public class ProjectionUtil implements Util {

    public static Matrix4f getMVPMatrix() {
        Camera camera = mc.gameRenderer.getMainCamera();

        float fov = getEffectiveFov();
        float aspect = getEffectiveAspectRatio();

        Matrix4f projMatrix = new Matrix4f().perspective(
                fov * ((float) Math.PI / 180.0F),
                aspect,
                0.05F,
                mc.gameRenderer.getDepthFar()
        );

        if ((Boolean) mc.options.bobView().get()) {
            Entity camEntity = mc.getCameraEntity();
            if (camEntity instanceof AbstractClientPlayer player) {
                ClientAvatarState avatarState = player.avatarState();
                float f = camera.getPartialTickTime();
                float g = avatarState.getBackwardsInterpolatedWalkDistance(f);
                float h = avatarState.getInterpolatedBob(f);

                PoseStack bobStack = new PoseStack();
                bobStack.translate(Mth.sin(g * (float) Math.PI) * h * 0.5F, -Math.abs(Mth.cos(g * (float) Math.PI) * h), 0.0F);
                bobStack.mulPose(Axis.ZP.rotationDegrees(Mth.sin(g * (float) Math.PI) * h * 3.0F));
                bobStack.mulPose(Axis.XP.rotationDegrees((float) (Math.abs(Mth.cos(g * (float) Math.PI - 0.2F)) * h * 5.0F)));

                projMatrix.mul(bobStack.last().pose());
            }
        }

        Quaternionf rot = camera.rotation().conjugate(new Quaternionf());
        Matrix4f viewMatrix = new Matrix4f().rotation(rot);

        return projMatrix.mul(viewMatrix);
    }

    public static Vector3f toScreen(double worldX, double worldY, double worldZ, Matrix4f mvpMatrix) {
        Camera camera = mc.gameRenderer.getMainCamera();
        Vec3 camPos = camera.position();

        Vector4f clip = new Vector4f(
                (float) (worldX - camPos.x),
                (float) (worldY - camPos.y),
                (float) (worldZ - camPos.z),
                1.0f
        );

        mvpMatrix.transform(clip);

        if (clip.w <= 0.05f) {
            return null;
        }

        float ndcX = clip.x / clip.w;
        float ndcY = clip.y / clip.w;

        float guiScale = (float) mc.getWindow().getGuiScale();
        float screenW = mc.getWindow().getWidth() / guiScale;
        float screenH = mc.getWindow().getHeight() / guiScale;

        float screenX = (ndcX + 1.0f) * 0.5f * screenW;
        float screenY = (1.0f - ndcY) * 0.5f * screenH;

        return new Vector3f(screenX, screenY, clip.w);
    }

    public static Vector3f toScreen(Vec3 pos, Matrix4f mvpMatrix) {
        return toScreen(pos.x, pos.y, pos.z, mvpMatrix);
    }

    public static Vector4f projectEntity(Entity entity, float tickDelta, Matrix4f mvpMatrix, float widthScale) {
        Camera camera = mc.gameRenderer.getMainCamera();
        Vec3 camPos = camera.position();

        double posX = Mth.lerp(tickDelta, entity.xo, entity.getX());
        double posY = Mth.lerp(tickDelta, entity.yo, entity.getY());
        double posZ = Mth.lerp(tickDelta, entity.zo, entity.getZ());
        Vec3 feet = new Vec3(posX, posY, posZ);

        float entityW = entity.getBbWidth();
        float entityH = entity.getBbHeight();
        double halfW = (entityW * 0.5) * widthScale;

        Vec3 toEntity = feet.subtract(camPos);
        double distSq = toEntity.lengthSqr();
        if (distSq < 0.05) return null;

        double xzLen = Math.sqrt(toEntity.x * toEntity.x + toEntity.z * toEntity.z);
        Vec3 rightVec;
        if (xzLen > 0.001) {
            rightVec = new Vec3(-toEntity.z / xzLen, 0, toEntity.x / xzLen);
        } else {
            rightVec = new Vec3(1, 0, 0);
        }

        Vec3 bLeft = feet.add(rightVec.scale(-halfW));
        Vec3 bRight = feet.add(rightVec.scale(halfW));
        Vec3 tLeft = bLeft.add(0, entityH, 0);
        Vec3 tRight = bRight.add(0, entityH, 0);

        Vector3f sBL = toScreen(bLeft, mvpMatrix);
        Vector3f sBR = toScreen(bRight, mvpMatrix);
        Vector3f sTL = toScreen(tLeft, mvpMatrix);
        Vector3f sTR = toScreen(tRight, mvpMatrix);

        if (sBL == null || sBR == null || sTL == null || sTR == null) {
            Vector3f sFeet = toScreen(feet, mvpMatrix);
            Vector3f sHead = toScreen(feet.add(0, entityH, 0), mvpMatrix);
            if (sFeet == null || sHead == null) return null;

            float h = Math.abs(sFeet.y - sHead.y);
            float w = h * (entityW / Math.max(0.1f, entityH)) * widthScale;
            return new Vector4f(sFeet.x - w * 0.5f, sHead.y, sFeet.x + w * 0.5f, sFeet.y);
        }

        float left = Math.min(Math.min(sBL.x, sBR.x), Math.min(sTL.x, sTR.x));
        float right = Math.max(Math.max(sBL.x, sBR.x), Math.max(sTL.x, sTR.x));
        float top = Math.min(Math.min(sBL.y, sBR.y), Math.min(sTL.y, sTR.y));
        float bottom = Math.max(Math.max(sBL.y, sBR.y), Math.max(sTL.y, sTR.y));

        return new Vector4f(left, top, right, bottom);
    }

    private static float getEffectiveFov() {
        CameraModule cam = CameraModule.getInstance();
        if (cam != null && cam.isFovOn()) {
            return cam.fovValue.getValue().floatValue();
        }
        return (float) (Integer) mc.options.fov().get();
    }

    private static float getEffectiveAspectRatio() {
        CameraModule cam = CameraModule.getInstance();
        if (cam != null && cam.isAspectRatioOn()) {
            return cam.ratio.getValue().floatValue();
        }
        return (float) mc.getWindow().getWidth() / Math.max(1.0f, (float) mc.getWindow().getHeight());
    }
}
