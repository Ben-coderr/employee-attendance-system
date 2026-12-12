package dz.pointage.client;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;

/**
 * TP7: HR notification client. It signs in with an HR, manager or management account, subscribes, and
 * prints every attendance event the server pushes. On the server it is one more Observer of the same
 * Subject as the web notifications (Observer pattern).
 *
 * <pre>
 * java -cp tcp-clients.jar dz.pointage.client.HRNotificationClient [host] [port]
 * </pre>
 */
public final class HRNotificationClient {

    private HRNotificationClient() {
    }

    public static void main(String[] args) throws IOException {
        String host = ServerConnection.host(args);
        int port = ServerConnection.port(args);
        BufferedReader stdin = new BufferedReader(new InputStreamReader(System.in, StandardCharsets.UTF_8));
        try (ServerConnection server = new ServerConnection(host, port)) {
            System.out.println(server.readLine());
            System.out.print("Username: ");
            String user = stdin.readLine();
            String password = ServerConnection.readPassword(stdin, "Password: ");
            String auth = server.request("AUTH|" + user + "|" + password);
            System.out.println(AttendanceSocketClient.format(auth));
            if (auth == null || !auth.startsWith("OK|")) {
                return;
            }
            String sub = server.request("SUBSCRIBE");
            System.out.println(AttendanceSocketClient.format(sub));
            if (sub == null || !sub.startsWith("OK|")) {
                return;
            }
            System.out.println("Waiting for attendance events (Ctrl+C to stop)...\n");
            String line;
            while ((line = server.readLine()) != null) {
                System.out.println(formatNotification(line));
            }
            System.out.println("The server closed the connection.");
        } catch (java.net.ConnectException e) {
            System.err.println("Cannot connect to " + host + ":" + port + " - is the attendance server running?");
        }
    }

    /** NOTIFICATION|TYPE|time|employee|department|message */
    static String formatNotification(String line) {
        String[] f = line.split("\\|", 6);
        if (f.length == 6 && f[0].equals("NOTIFICATION")) {
            return String.format("[%s] %-18s %s (%s)%n    %s", f[2], f[1], f[3], f[4], f[5]);
        }
        return line.replace('|', ' ');
    }
}
