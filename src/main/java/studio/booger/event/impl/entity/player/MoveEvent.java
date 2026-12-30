package studio.booger.event.impl.entity.player;

import studio.booger.event.Event;
import net.minecraft.world.phys.Vec3;

public class MoveEvent extends Event {
    private Vec3 vec;
    private boolean stop;

    public MoveEvent(Vec3 vec) {
        this(vec, false);
    }

    public MoveEvent(Vec3 vec, boolean stop) {
        this.vec = vec;
        this.stop = stop;
    }

    public Vec3 getVec() {
        return vec;
    }

    public void setVec(Vec3 vec) {
        this.vec = vec;
    }

    public double getX() {
        return vec.x;
    }

    public double getY() {
        return vec.y;
    }

    public double getZ() {
        return vec.z;
    }

    public void setX(double x) {
        vec = new Vec3(x, vec.y, vec.z);
    }

    public void setY(double y) {
        vec = new Vec3(vec.x, y, vec.z);
    }

    public void setZ(double z) {
        vec = new Vec3(vec.x, vec.y, z);
    }

    public boolean isStop() {
        return stop;
    }

    public void setStop(boolean stop) {
        this.stop = stop;
    }
}
