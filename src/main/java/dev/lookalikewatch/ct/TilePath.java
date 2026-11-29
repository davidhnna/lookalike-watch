package dev.lookalikewatch.ct;

/** Static CT API tile path encoding (c2sp.org/static-ct-api): 1234067 → {@code x001/x234/067}. */
public final class TilePath {

    private TilePath() {
    }

    public static String index(long n) {
        if (n < 0) {
            throw new IllegalArgumentException("negative tile index " + n);
        }
        String digits = Long.toString(n);
        digits = "0".repeat((3 - digits.length() % 3) % 3) + digits;
        StringBuilder path = new StringBuilder();
        for (int i = 0; i < digits.length(); i += 3) {
            if (i > 0) {
                path.append('/');
            }
            if (i + 3 < digits.length()) {
                path.append('x');
            }
            path.append(digits, i, i + 3);
        }
        return path.toString();
    }

    public static String dataTile(long n) {
        return "tile/data/" + index(n);
    }
}
