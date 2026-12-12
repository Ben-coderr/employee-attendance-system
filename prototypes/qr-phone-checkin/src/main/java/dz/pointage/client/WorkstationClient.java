package dz.pointage.client;

import com.google.zxing.BarcodeFormat;
import com.google.zxing.EncodeHintType;
import com.google.zxing.WriterException;
import com.google.zxing.common.BitMatrix;
import com.google.zxing.qrcode.QRCodeWriter;
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel;
import dz.pointage.security.RemoteSessionDetector;
import dz.pointage.server.AttendanceServer.Args;

import javax.swing.BorderFactory;
import javax.swing.ImageIcon;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.SwingConstants;
import javax.swing.SwingUtilities;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Font;
import java.awt.GraphicsEnvironment;
import java.awt.image.BufferedImage;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

/**
 * PC workstation client (PBS 1.0): shows a high-contrast QR code that rotates every 10 s (FR-01),
 * hides it during a remote-desktop session (FR-02), supports a shared kiosk mode (FR-03) and shows
 * the connection status with automatic reconnection (NFR-03).
 *
 * <pre>
 * WorkstationClient --pc PC-001 [--host localhost] [--port 5000] [--kiosk] [--refresh 10]
 *                   [--qr-file data/runtime/current_qr.txt] [--headless] [--no-remote-check]
 * </pre>
 * --qr-file writes the current payload to a file so PhoneSimulator can "scan" it without a camera.
 */
public class WorkstationClient {

    private static final DateTimeFormatter HMS = DateTimeFormatter.ofPattern("HH:mm:ss");

    private final String host;
    private final int port;
    private final String pcId;
    private final boolean kiosk;
    private final Path qrFile;
    private final boolean headless;
    private boolean remoteCheck = true;
    private JLabel qrLabel;
    private JLabel statusLabel;
    private boolean alertSent;

    public WorkstationClient(String host, int port, String pcId, boolean kiosk, Path qrFile, boolean headless) {
        this.host = host;
        this.port = port;
        this.pcId = pcId;
        this.kiosk = kiosk;
        this.qrFile = qrFile;
        this.headless = headless || GraphicsEnvironment.isHeadless();
    }

    public static void main(String[] args) {
        Args a = new Args(args);
        String qr = a.text("--qr-file", null);
        WorkstationClient c = new WorkstationClient(a.text("--host", "localhost"), a.integer("--port", 5000),
                a.text("--pc", "PC-001"), a.flag("--kiosk"), qr == null ? null : Path.of(qr), a.flag("--headless"));
        c.remoteCheck = !a.flag("--no-remote-check");   // classroom demo only: never in production
        c.run(a.integer("--refresh", 10));
    }

    public void run(int refreshSeconds) {
        if (!headless) {
            SwingUtilities.invokeLater(this::buildWindow);
        }
        ScheduledExecutorService timer = Executors.newSingleThreadScheduledExecutor();
        timer.scheduleAtFixedRate(this::refresh, 0, refreshSeconds, TimeUnit.SECONDS);
    }

    /** One cycle: remote-session check, then fetch a fresh token and redraw. */
    void refresh() {
        Optional<String> remote = remoteCheck ? RemoteSessionDetector.detect() : Optional.empty();
        if (remote.isPresent()) {
            show(null, "SECURITY: QR hidden - " + remote.get(), Color.RED);
            if (!alertSent) {
                try {
                    Net.request(host, port, "ALERT|" + pcId + "|" + remote.get());
                    alertSent = true;
                } catch (Exception ignored) {
                    // reported at the next cycle
                }
            }
            return;
        }
        alertSent = false;
        try {
            String response = Net.request(host, port, "NONCE|" + pcId);
            if (!response.startsWith("QR|")) {
                show(null, "Server refused: " + response, Color.RED);
                return;
            }
            String payload = response.substring(3, response.lastIndexOf('|'));
            if (qrFile != null) {
                if (qrFile.getParent() != null) {
                    Files.createDirectories(qrFile.getParent());
                }
                Files.writeString(qrFile, payload, StandardCharsets.UTF_8);
            }
            show(payload, "Connected - " + (kiosk ? "KIOSK " : "") + pcId + " - refreshed "
                    + LocalTime.now().format(HMS), new Color(0x0D9488));
        } catch (Exception e) {
            show(null, "Server unreachable (" + e.getMessage() + ") - retrying...", new Color(0xD97706));
        }
    }

    private void show(String payload, String status, Color color) {
        if (headless) {
            System.out.println("[" + pcId + "] " + status + (payload == null ? "" : "\n  QR payload: " + payload));
            return;
        }
        BufferedImage img = payload == null ? null : qrImage(payload, 360);
        SwingUtilities.invokeLater(() -> {
            if (qrLabel == null) {
                return;
            }
            qrLabel.setIcon(img == null ? null : new ImageIcon(img));
            qrLabel.setText(img == null ? "QR unavailable" : null);
            statusLabel.setText(status);
            statusLabel.setForeground(color);
        });
    }

    private void buildWindow() {
        JFrame f = new JFrame("Pointage - " + (kiosk ? "Kiosk " : "Workstation ") + pcId);
        JPanel p = new JPanel(new BorderLayout(10, 10));
        p.setBorder(BorderFactory.createEmptyBorder(16, 16, 16, 16));
        p.setBackground(Color.WHITE);
        JLabel title = new JLabel(kiosk ? "Scan to check in / out" : "Scan with your registered phone",
                SwingConstants.CENTER);
        title.setFont(title.getFont().deriveFont(Font.BOLD, 20f));
        qrLabel = new JLabel("Connecting...", SwingConstants.CENTER);
        statusLabel = new JLabel(" ", SwingConstants.CENTER);
        p.add(title, BorderLayout.NORTH);
        p.add(qrLabel, BorderLayout.CENTER);
        p.add(statusLabel, BorderLayout.SOUTH);
        f.setContentPane(p);
        f.setSize(460, 540);
        f.setLocationRelativeTo(null);
        f.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        if (kiosk) {
            f.setAlwaysOnTop(true);
        }
        f.setVisible(true);
    }

    static BufferedImage qrImage(String text, int size) {
        try {
            BitMatrix m = new QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, size, size,
                    Map.of(EncodeHintType.ERROR_CORRECTION, ErrorCorrectionLevel.M, EncodeHintType.MARGIN, 2));
            BufferedImage img = new BufferedImage(size, size, BufferedImage.TYPE_INT_RGB);
            for (int x = 0; x < size; x++) {
                for (int y = 0; y < size; y++) {
                    img.setRGB(x, y, m.get(x, y) ? 0x000000 : 0xFFFFFF);
                }
            }
            return img;
        } catch (WriterException e) {
            throw new IllegalStateException(e);
        }
    }
}
