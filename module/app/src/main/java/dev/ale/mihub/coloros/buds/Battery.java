package dev.ale.mihub.coloros.buds;

/** Percent per part, -1 when absent. */
public record Battery(int left, int right, int box, boolean charging) {
    /** The lower of the two buds, as phones show it. The case is used only when no bud reports. */
    public int level() {
        if (left < 0 && right < 0) return box;
        if (left < 0) return right;
        if (right < 0) return left;
        return Math.min(left, right);
    }

    /** For the way to our app. Empty when the parts are not known one by one. */
    public String parts() { return left < 0 && right < 0 ? "" : left + "," + right + "," + box; }

    /** Samsung and Huawei send 0 for a part that is not there. A part with an empty battery cannot send anything either. */
    static int percent(byte b) {
        int v = b & 0xFF;
        return v == 0 || v > 100 ? -1 : v;
    }
}
