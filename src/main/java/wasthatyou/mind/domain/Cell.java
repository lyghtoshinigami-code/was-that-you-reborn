package wasthatyou.mind.domain;

/** Regional coordinates only. Block positions must stay with the sensor. */
public record Cell(int x, int y, int z) {
    private static final java.util.regex.Pattern DIMENSION =
        java.util.regex.Pattern.compile("[a-z0-9_.-]+:[a-z0-9_./-]+");

    public void validateRegion(String dimension) {
        if (dimension.length() > 128 || !DIMENSION.matcher(dimension).matches()
                || Math.abs((long) x) > 3_750_000 || Math.abs((long) z) > 3_750_000 || Math.abs((long) y) > 512)
            throw new IllegalArgumentException("Invalid region");
    }

    public static Cell fromBlock(int x, int y, int z) {
        return new Cell(Math.floorDiv(x, 8), Math.floorDiv(y, 4), Math.floorDiv(z, 8));
    }
}
