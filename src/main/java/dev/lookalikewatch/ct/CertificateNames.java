package dev.lookalikewatch.ct;

import java.io.ByteArrayInputStream;
import java.security.cert.CertificateException;
import java.security.cert.CertificateFactory;
import java.security.cert.X509Certificate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import javax.naming.InvalidNameException;
import javax.naming.ldap.LdapName;
import javax.naming.ldap.Rdn;

/**
 * Extracts DNS SANs, issuer and validity from a DER certificate with the JDK's
 * {@link CertificateFactory}. Precertificates parse fine: the CT poison extension is just an
 * unrecognised critical extension, which only matters for path validation, not parsing.
 */
public final class CertificateNames {

    private static final int SAN_DNS_NAME = 2;

    private CertificateNames() {
    }

    public static Optional<CtEntry> extract(String source, DataTileParser.TileLeaf leaf) {
        X509Certificate cert;
        try {
            cert = (X509Certificate) CertificateFactory.getInstance("X.509")
                    .generateCertificate(new ByteArrayInputStream(leaf.certificateDer()));
        } catch (CertificateException | RuntimeException e) {
            return Optional.empty(); // a few CT entries are malformed; skip them, don't stall the log
        }
        List<String> names = new ArrayList<>();
        try {
            Collection<List<?>> sans = cert.getSubjectAlternativeNames();
            if (sans != null) {
                for (List<?> san : sans) {
                    if (san.size() >= 2 && san.get(0) instanceof Integer type && type == SAN_DNS_NAME
                            && san.get(1) instanceof String name) {
                        names.add(name);
                    }
                }
            }
        } catch (CertificateException | RuntimeException e) {
            return Optional.empty();
        }
        return Optional.of(new CtEntry(source, leaf.index(), leaf.precertificate(), names,
                issuer(cert), cert.getNotBefore().toInstant()));
    }

    /** {@code "Let's Encrypt (R12)"} from {@code CN=R12,O=Let's Encrypt,C=US}. */
    static String issuer(X509Certificate cert) {
        String dn = cert.getIssuerX500Principal().getName();
        try {
            String org = null;
            String cn = null;
            for (Rdn rdn : new LdapName(dn).getRdns()) {
                if (rdn.getType().equalsIgnoreCase("O")) {
                    org = rdn.getValue().toString();
                } else if (rdn.getType().equalsIgnoreCase("CN")) {
                    cn = rdn.getValue().toString();
                }
            }
            if (org != null && cn != null) {
                return org + " (" + cn + ")";
            }
            return org != null ? org : cn != null ? cn : dn;
        } catch (InvalidNameException e) {
            return dn;
        }
    }
}
