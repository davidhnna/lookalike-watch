package dev.lookalikewatch.ct;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.MessageDigest;
import java.security.Signature;
import java.security.spec.ECGenParameterSpec;
import java.util.Base64;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** Signs checkpoints with a throwaway P-256 key exactly the way a static-ct-api log does. */
class CheckpointVerifierTest {

    private static final String ORIGIN = "log.example.test/2027h1";
    private static final byte[] ROOT = new byte[32];

    private static KeyPair keys;
    private static byte[] logId;
    private static String spki;

    @BeforeAll
    static void keys() throws Exception {
        KeyPairGenerator gen = KeyPairGenerator.getInstance("EC");
        gen.initialize(new ECGenParameterSpec("secp256r1"));
        keys = gen.generateKeyPair();
        byte[] der = keys.getPublic().getEncoded();
        logId = MessageDigest.getInstance("SHA-256").digest(der);
        spki = Base64.getEncoder().encodeToString(der);
        ROOT[0] = 42;
    }

    private static CheckpointVerifier verifier() {
        return new CheckpointVerifier(ORIGIN, spki, Base64.getEncoder().encodeToString(logId));
    }

    /** Builds a signed note; {@code signedSize} lets a test sign a different size than it claims. */
    private static byte[] note(String origin, long claimedSize, long signedSize, String extraSigLines) throws Exception {
        long timestamp = 1_764_000_000_000L;
        ByteBuffer tbs = ByteBuffer.allocate(50);
        tbs.put((byte) 0).put((byte) 1).putLong(timestamp).putLong(signedSize).put(ROOT);
        Signature ecdsa = Signature.getInstance("SHA256withECDSA");
        ecdsa.initSign(keys.getPrivate());
        ecdsa.update(tbs.array());
        byte[] sig = ecdsa.sign();

        ByteBuffer blob = ByteBuffer.allocate(4 + 8 + 2 + 2 + sig.length);
        blob.put(CheckpointVerifier.keyId(origin, logId)).putLong(timestamp)
                .put((byte) 4).put((byte) 3).putShort((short) sig.length).put(sig);
        String body = origin + "\n" + claimedSize + "\n" + Base64.getEncoder().encodeToString(ROOT) + "\n";
        return (body + "\n" + extraSigLines
                + "— " + origin + " " + Base64.getEncoder().encodeToString(blob.array()) + "\n")
                .getBytes(StandardCharsets.UTF_8);
    }

    @Test
    void acceptsValidCheckpointAndIgnoresThirdPartySignatures() throws Exception {
        byte[] raw = note(ORIGIN, 70_000, 70_000, "— grease.invalid AAAAAAAAAAAAAAAAAAAAAA==\n");

        Checkpoint cp = verifier().verify(Checkpoint.parse(raw));

        assertThat(cp.origin()).isEqualTo(ORIGIN);
        assertThat(cp.treeSize()).isEqualTo(70_000);
        assertThat(cp.rootHash()).isEqualTo(ROOT);
        assertThat(cp.signatures()).hasSize(2);
    }

    @Test
    void rejectsTamperedTreeSize() throws Exception {
        byte[] raw = note(ORIGIN, 99_999, 70_000, "");

        assertThatThrownBy(() -> verifier().verify(Checkpoint.parse(raw)))
                .isInstanceOf(MalformedCtDataException.class)
                .hasMessageContaining("does not verify");
    }

    @Test
    void rejectsCheckpointFromAnotherOrigin() throws Exception {
        byte[] raw = note("other.example.test/2027h1", 70_000, 70_000, "");

        assertThatThrownBy(() -> verifier().verify(Checkpoint.parse(raw)))
                .isInstanceOf(MalformedCtDataException.class)
                .hasMessageContaining("origin");
    }

    @Test
    void rejectsUnsignedCheckpoint() {
        byte[] raw = (ORIGIN + "\n1\n" + Base64.getEncoder().encodeToString(ROOT) + "\n\n").getBytes(StandardCharsets.UTF_8);

        assertThatThrownBy(() -> verifier().verify(Checkpoint.parse(raw)))
                .isInstanceOf(MalformedCtDataException.class)
                .hasMessageContaining("no signature");
    }

    @Test
    void rejectsMalformedBody() {
        assertThatThrownBy(() -> Checkpoint.parse("just one line".getBytes(StandardCharsets.UTF_8)))
                .isInstanceOf(MalformedCtDataException.class);
        assertThatThrownBy(() -> Checkpoint.parse((ORIGIN + "\nnot-a-number\nAA==\n\n").getBytes(StandardCharsets.UTF_8)))
                .isInstanceOf(MalformedCtDataException.class);
    }

    @Test
    void originDropsSchemeAndTrailingSlash() {
        CtLog log = new CtLog("Let's Encrypt", "d", "id", "key", "https://log.sycamore.ct.letsencrypt.org/2027h1/",
                "https://mon.sycamore.ct.letsencrypt.org/2027h1/", "usable", null, null);
        assertThat(log.origin()).isEqualTo("log.sycamore.ct.letsencrypt.org/2027h1");
    }
}
