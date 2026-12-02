package dev.lookalikewatch.ct;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.KeyFactory;
import java.security.MessageDigest;
import java.security.PublicKey;
import java.security.Signature;
import java.security.spec.X509EncodedKeySpec;
import java.util.Arrays;
import java.util.Base64;

/**
 * Verifies a checkpoint's RFC 6962-style note signature (static-ct-api "RFC6962NoteSignature"),
 * using only the JDK.
 *
 * <p>The key ID is the first 4 bytes of SHA-256(origin || 0x0A || 0x05 || logID). The signature
 * blob after the key ID is {@code uint64 timestamp || DigitallySigned}, where the signed input is
 * the RFC 6962 TreeHeadSignature: version 0, signature type 1 (tree_hash), timestamp, tree size,
 * root hash.
 */
public final class CheckpointVerifier {

    private static final int HASH_SHA256 = 4;
    private static final int SIG_RSA = 1;
    private static final int SIG_ECDSA = 3;

    private final String origin;
    private final PublicKey publicKey;
    private final byte[] keyId;

    public CheckpointVerifier(String origin, String base64Spki, String base64LogId) {
        this.origin = origin;
        byte[] spki = Base64.getDecoder().decode(base64Spki);
        byte[] logId = Base64.getDecoder().decode(base64LogId);
        this.publicKey = decodeKey(spki);
        this.keyId = keyId(origin, logId);
    }

    public static CheckpointVerifier forLog(CtLog log) {
        return new CheckpointVerifier(log.origin(), log.key(), log.logId());
    }

    /** @throws MalformedCtDataException unless a valid signature from this log is present */
    public Checkpoint verify(Checkpoint cp) {
        if (!origin.equals(cp.origin())) {
            throw new MalformedCtDataException("checkpoint origin '" + cp.origin() + "' != expected '" + origin + "'");
        }
        for (Checkpoint.NoteSignature sig : cp.signatures()) {
            if (sig.keyName().equals(origin) && sig.blob().length > 4
                    && Arrays.equals(Arrays.copyOf(sig.blob(), 4), keyId)) {
                if (verifies(cp, sig.blob())) {
                    return cp;
                }
                throw new MalformedCtDataException("checkpoint signature from " + origin + " does not verify");
            }
        }
        throw new MalformedCtDataException("checkpoint has no signature from " + origin);
    }

    private boolean verifies(Checkpoint cp, byte[] blob) {
        ByteBuffer in = ByteBuffer.wrap(blob, 4, blob.length - 4);
        if (in.remaining() < 8 + 1 + 1 + 2) {
            return false;
        }
        long timestamp = in.getLong();
        int hashAlg = Byte.toUnsignedInt(in.get());
        int sigAlg = Byte.toUnsignedInt(in.get());
        int sigLen = Short.toUnsignedInt(in.getShort());
        if (hashAlg != HASH_SHA256 || sigLen != in.remaining()) {
            return false;
        }
        byte[] signature = new byte[sigLen];
        in.get(signature);

        ByteBuffer signed = ByteBuffer.allocate(1 + 1 + 8 + 8 + 32);
        signed.put((byte) 0).put((byte) 1).putLong(timestamp).putLong(cp.treeSize()).put(cp.rootHash());
        try {
            Signature verifier = Signature.getInstance(switch (sigAlg) {
                case SIG_ECDSA -> "SHA256withECDSA";
                case SIG_RSA -> "SHA256withRSA";
                default -> throw new MalformedCtDataException("unsupported signature algorithm " + sigAlg);
            });
            verifier.initVerify(publicKey);
            verifier.update(signed.array());
            return verifier.verify(signature);
        } catch (GeneralSecurityException e) {
            return false;
        }
    }

    static byte[] keyId(String keyName, byte[] logId) {
        try {
            MessageDigest sha = MessageDigest.getInstance("SHA-256");
            sha.update(keyName.getBytes(StandardCharsets.UTF_8));
            sha.update((byte) 0x0A);
            sha.update((byte) 0x05);
            sha.update(logId);
            return Arrays.copyOf(sha.digest(), 4);
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }

    private static PublicKey decodeKey(byte[] spki) {
        for (String alg : new String[] {"EC", "RSA"}) {
            try {
                return KeyFactory.getInstance(alg).generatePublic(new X509EncodedKeySpec(spki));
            } catch (GeneralSecurityException ignored) {
                // try the next algorithm
            }
        }
        throw new IllegalArgumentException("log key is neither EC nor RSA");
    }
}
