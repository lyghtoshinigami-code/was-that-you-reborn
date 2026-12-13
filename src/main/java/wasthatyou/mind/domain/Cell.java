package wasthatyou.mind.domain;

/** Regional coordinates only. Block positions must stay with the sensor. */
public record Cell(int x, int y, int z) {
    public static Cell fromBlock(int x, int y, int z) {
        return new Cell(Math.floorDiv(x, 8), Math.floorDiv(y, 4), Math.floorDiv(z, 8));
    }
}
