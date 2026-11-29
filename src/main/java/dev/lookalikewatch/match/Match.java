package dev.lookalikewatch.match;

/**
 * @param domain ASCII form of the matched name (wildcard prefix removed)
 * @param score  0..1, higher means more convincing
 * @param reason human-readable, e.g. {@code "1 edit from acmedental.ca: 'e'→'w'"}
 */
public record Match(String domain, MatchKind kind, double score, String reason) {
}
