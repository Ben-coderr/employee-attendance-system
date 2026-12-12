package dz.pointage.client;

import dz.pointage.security.CryptoUtil;
import dz.pointage.security.NonceService;
import dz.pointage.server.AttendanceServer.Args;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyPair;
import java.security.PrivateKey;
import java.util.Properties;

/**
 * Simulates the employee's trusted smartphone (FR-04). The key pair stays in a local file
 * (phone-&lt;emp&gt;.key), playing the role of Android Keystore / iOS Secure Enclave.
 *
 * <pre>
 *  PhoneSimulator enroll &lt;empId&gt; --hr &lt;hrId&gt;           HR registers this phone's public key
 *  PhoneSimulator scan &lt;empId&gt; IN|OUT --qr "&lt;payload&gt;"  scan the QR text shown by the PC
 *  PhoneSimulator scan &lt;empId&gt; IN --qr-file qr.txt     "camera" = file written by the workstation
 * </pre>
 */
public class PhoneSimulator {

    public static void main(String[] args) throws Exception {
        if (args.length < 2) {
            System.out.println("Usage: enroll <empId> --hr <hrId> | scan <empId> <IN|OUT|...> (--qr <payload> | --qr-file <file>)");
            return;
        }
        Args a = new Args(args);
        String host = a.text("--host", "localhost");
        int port = a.integer("--port", 5000);
        Path keyDir = Path.of(a.text("--keys", "data/phones"));
        String emp = args[1].toUpperCase();
        Path keyFile = keyDir.resolve("phone-" + emp + ".key");

        if (args[0].equals("enroll")) {
            KeyPair kp = CryptoUtil.newDeviceKeyPair();
            String hr = a.text("--hr", "");
            String response = Net.request(host, port, "ENROLL|" + hr + "|" + emp + "|"
                    + a.text("--label", "Phone of " + emp) + "|" + CryptoUtil.encode(kp.getPublic()));
            System.out.println(response);
            if (response.startsWith("OK")) {
                Properties p = new Properties();
                p.setProperty("private", CryptoUtil.encode(kp.getPrivate()));
                p.setProperty("public", CryptoUtil.encode(kp.getPublic()));
                Files.createDirectories(keyDir);
                try (var w = Files.newBufferedWriter(keyFile, StandardCharsets.UTF_8)) {
                    p.store(w, "Simulated secure-element key of " + emp + " - never leaves the phone");
                }
            }
        } else if (args[0].equals("scan")) {
            String type = args[2].toUpperCase();
            String payload = a.text("--qr", null);
            if (payload == null) {
                Path qrFile = Path.of(a.text("--qr-file", "data/runtime/current_qr.txt"));
                if (Files.notExists(qrFile)) {
                    System.out.println("ERROR|No QR to scan: " + qrFile + " does not exist (is the WorkstationClient "
                            + "running with --qr-file, and is its QR shown?)");
                    return;
                }
                payload = Files.readString(qrFile).trim();
            }
            NonceService.QrToken qr = NonceService.QrToken.parse(payload);
            PrivateKey key;
            if (Files.exists(keyFile)) {
                Properties p = new Properties();
                try (var r = Files.newBufferedReader(keyFile, StandardCharsets.UTF_8)) {
                    p.load(r);
                }
                key = CryptoUtil.decodePrivate(p.getProperty("private"));
            } else {
                System.out.println("(this phone is not enrolled: signing with a random key - expect a rejection)");
                key = CryptoUtil.newDeviceKeyPair().getPrivate();
            }
            String sig = CryptoUtil.sign(key, CryptoUtil.scanMessage(qr.pcId(), qr.nonce(), emp, type));
            System.out.println(Net.request(host, port, "SCAN|" + emp + "|" + type + "|" + sig + "|" + payload));
        } else {
            System.out.println("Unknown command " + args[0]);
        }
    }
}
