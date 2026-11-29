package dev.lookalikewatch.ct;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;

/**
 * A parsed tlog checkpoint wrapped in a signed note:
 *
 * <pre>
 * origin
 * tree size (decimal)
 * root hash (base64)
 * [extension lines]
 *
 * — key-name base64(key-id || signature)
 * </pre>
 *
 * @param signedText the note text the signatures cover: every body line, each ending in '\n'
 */
public record Checkpoint(String origin, long treeSize, byte[] rootHash, String signedText, List<NoteSignature> signatures) {

    /** One signature line. {@code blob} is the base64-decoded value: 4-byte key ID then signature. */
    public record NoteSignature(String keyName, byte[] blob) {
    }

    private static final String SIGNATURE_PREFIX = "— ";

    public static Checkpoint parse(byte[] raw) {
        String text = new String(raw, StandardCharsets.UTF_8);
        int split = text.indexOf("\n\n");
        if (split < 0) {
            throw new MalformedCtDataException("checkpoint has no signature block");
        }
        String signedText = text.substring(0, split + 1);
        String[] body = signedText.split("\n");
        if (body.length < 3) {
            throw new MalformedCtDataException("checkpoint body needs origin, size and hash lines");
        }
        long size;
        byte[] hash;
        try {
            size = Long.parseLong(body[1]);
            hash = Base64.getDecoder().decode(body[2]);
        } catch (IllegalArgumentException e) {
            throw new MalformedCtDataException("bad checkpoint size/hash line: " + e.getMessage());
        }
        if (size < 0 || hash.length != 32) {
            throw new MalformedCtDataException("bad checkpoint size or hash length");
        }

        List<NoteSignature> signatures = new ArrayList<>();
        for (String line : text.substring(split + 2).split("\n")) {
            if (!line.startsWith(SIGNATURE_PREFIX)) {
                continue;
            }
            String[] parts = line.substring(SIGNATURE_PREFIX.length()).split(" ");
            if (parts.length != 2) {
                continue;
            }
            try {
                signatures.add(new NoteSignature(parts[0], Base64.getDecoder().decode(parts[1])));
            } catch (IllegalArgumentException ignored) {
                // Unknown or malformed third-party signature lines must be ignored, not fatal.
            }
        }
        return new Checkpoint(body[0], size, hash, signedText, List.copyOf(signatures));
    }
}
