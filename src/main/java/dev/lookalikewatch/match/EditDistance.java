package dev.lookalikewatch.match;

/**
 * Damerau-Levenshtein distance, restricted ("optimal string alignment") variant: insertions,
 * deletions, substitutions and adjacent transpositions each cost 1. This is the variant typosquat
 * tooling normally means, and it is what "1 edit" refers to in alert reasons.
 */
public final class EditDistance {

    private EditDistance() {
    }

    public static int damerauLevenshtein(String a, String b) {
        int n = a.length();
        int m = b.length();
        int[][] d = new int[n + 1][m + 1];
        for (int i = 0; i <= n; i++) {
            d[i][0] = i;
        }
        for (int j = 0; j <= m; j++) {
            d[0][j] = j;
        }
        for (int i = 1; i <= n; i++) {
            for (int j = 1; j <= m; j++) {
                int cost = a.charAt(i - 1) == b.charAt(j - 1) ? 0 : 1;
                int best = Math.min(Math.min(d[i - 1][j] + 1, d[i][j - 1] + 1), d[i - 1][j - 1] + cost);
                if (i > 1 && j > 1 && a.charAt(i - 1) == b.charAt(j - 2) && a.charAt(i - 2) == b.charAt(j - 1)) {
                    best = Math.min(best, d[i - 2][j - 2] + 1);
                }
                d[i][j] = best;
            }
        }
        return d[n][m];
    }

    /**
     * Describes a single edit turning {@code target} into {@code candidate}, e.g.
     * {@code "'m'→'n'"}, {@code "transposed 'nt'→'tn'"}, {@code "extra 'c'"}, {@code "missing 'e'"}.
     * Only meaningful when the distance is exactly 1.
     */
    public static String describeSingleEdit(String candidate, String target) {
        int i = 0;
        int limit = Math.min(candidate.length(), target.length());
        while (i < limit && candidate.charAt(i) == target.charAt(i)) {
            i++;
        }
        if (candidate.length() == target.length()) {
            if (i + 1 < candidate.length()
                    && candidate.charAt(i) == target.charAt(i + 1)
                    && candidate.charAt(i + 1) == target.charAt(i)) {
                return "transposed '" + target.substring(i, i + 2) + "'→'" + candidate.substring(i, i + 2) + "'";
            }
            return "'" + target.charAt(i) + "'→'" + candidate.charAt(i) + "'";
        }
        if (candidate.length() > target.length()) {
            return "extra '" + candidate.charAt(i) + "'";
        }
        return "missing '" + target.charAt(i) + "'";
    }
}
