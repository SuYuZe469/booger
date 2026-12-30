package studio.booger.util.movement;

public final class FlightAscentReset {
    private boolean ascending;

    public boolean update(boolean nextAscending) {
        boolean entered = nextAscending && !ascending;
        ascending = nextAscending;
        return entered;
    }

    public void reset() {
        ascending = false;
    }

    public static double[] limitHorizontal(double x, double z, double startSpeed) {
        double horizontal = Math.hypot(x, z);
        if (horizontal <= startSpeed || horizontal == 0) return new double[]{x, z};
        double scale = startSpeed / horizontal;
        return new double[]{x * scale, z * scale};
    }
}
