package dz.pointage.security;

import java.util.Locale;
import java.util.Optional;
import java.util.Set;

/**
 * FR-02: detects a remote-control session on the workstation. If someone at home controls the office PC
 * through RDP / AnyDesk / TeamViewer, the QR code must not be shown (it would prove nothing about presence).
 */
public final class RemoteSessionDetector {

    /**
     * Executable names (without path or .exe), matched exactly: substring matching gave false positives,
     * e.g. macOS's own /usr/libexec/parsecd (Siri service) is not the Parsec remote-desktop tool.
     */
    private static final Set<String> REMOTE_TOOLS = Set.of(
        "anydesk", "teamviewer", "teamviewer_service", "rustdesk", "winvnc", "tvnserver", "vncserver",
        "x11vnc", "remoting_host", "screenconnect.clientservice", "screensharingd");

    private RemoteSessionDetector() {
    }

    public static String executableName(String command) {
        String name = command.substring(Math.max(command.lastIndexOf('/'), command.lastIndexOf('\\')) + 1)
                .toLowerCase(Locale.ROOT);
        return name.endsWith(".exe") ? name.substring(0, name.length() - 4) : name;
    }

    /** @return the reason if a remote session is active, empty otherwise. */
    public static Optional<String> detect() {
        String session = System.getenv("SESSIONNAME");                 // Windows: "Console" or "RDP-Tcp#3"
        if (session != null && session.toUpperCase(Locale.ROOT).startsWith("RDP")) {
            return Optional.of("Windows Remote Desktop session (" + session + ")");
        }
        return ProcessHandle.allProcesses()
                .map(p -> p.info().command().orElse(""))
                .filter(cmd -> !cmd.isEmpty())
                .map(RemoteSessionDetector::executableName)
                .filter(REMOTE_TOOLS::contains)
                .findFirst()
                .map(tool -> "Remote-control tool running: " + tool);
    }
}
