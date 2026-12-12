package dz.pointage.security;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.KeyFactory;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.PrivateKey;
import java.security.PublicKey;
import java.security.Signature;
import java.security.spec.ECGenParameterSpec;
import java.security.spec.PKCS8EncodedKeySpec;
import java.security.spec.X509EncodedKeySpec;
import java.util.Base64;

/**
 * ECDSA P-256 / SHA-256: the algorithm offered by Android Keystore and iOS Secure Enclave.
 * The phone keeps the private key; the server only stores the public key (trusted_devices.public_key).
 */
public final class CryptoUtil {

    private static final String ALGO = "SHA256withECDSA";

    private CryptoUtil() {
    }

    public static KeyPair newDeviceKeyPair() throws GeneralSecurityException {
        KeyPairGenerator g = KeyPairGenerator.getInstance("EC");
        g.initialize(new ECGenParameterSpec("secp256r1"));
        return g.generateKeyPair();
    }

    /** What the phone signs: binds the PC, the single-use nonce, the employee and the event type. */
    public static String scanMessage(String pcId, String nonce, String employeeId, String eventType) {
        return String.join("|", "PTG1", pcId, nonce, employeeId, eventType);
    }

    public static String sign(PrivateKey key, String message) throws GeneralSecurityException {
        Signature s = Signature.getInstance(ALGO);
        s.initSign(key);
        s.update(message.getBytes(StandardCharsets.UTF_8));
        return Base64.getEncoder().encodeToString(s.sign());
    }

    public static boolean verify(PublicKey key, String message, String signatureB64) {
        try {
            Signature s = Signature.getInstance(ALGO);
            s.initVerify(key);
            s.update(message.getBytes(StandardCharsets.UTF_8));
            return s.verify(Base64.getDecoder().decode(signatureB64));
        } catch (GeneralSecurityException | IllegalArgumentException e) {
            return false;   // malformed signature = invalid signature
        }
    }

    public static String encode(PublicKey key) {
        return Base64.getEncoder().encodeToString(key.getEncoded());
    }

    public static String encode(PrivateKey key) {
        return Base64.getEncoder().encodeToString(key.getEncoded());
    }

    public static PublicKey decodePublic(String b64) throws GeneralSecurityException {
        return KeyFactory.getInstance("EC").generatePublic(new X509EncodedKeySpec(Base64.getDecoder().decode(b64)));
    }

    public static PrivateKey decodePrivate(String b64) throws GeneralSecurityException {
        return KeyFactory.getInstance("EC").generatePrivate(new PKCS8EncodedKeySpec(Base64.getDecoder().decode(b64)));
    }
}
