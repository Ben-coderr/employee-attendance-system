package dz.pointage.client;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;

/**
 * TP6: interactive console client. It signs in with a normal application account, then looks up the
 * attendance of an employee on a date; the server answers from the central database.
 *
 * <pre>
 * java -jar tcp-clients.jar [host] [port]        (defaults: localhost 5000)
 * </pre>
 */
public final class AttendanceSocketClient {

    private AttendanceSocketClient() {
    }

    public static void main(String[] args) throws IOException {
        String host = ServerConnection.host(args);
        int port = ServerConnection.port(args);
        BufferedReader stdin = new BufferedReader(new InputStreamReader(System.in, StandardCharsets.UTF_8));
        try (ServerConnection server = new ServerConnection(host, port)) {
            System.out.println("Connected to " + host + ":" + port);
            System.out.println(format(server.readLine()));

            System.out.print("Username: ");
            String user = stdin.readLine();
            String password = ServerConnection.readPassword(stdin, "Password: ");
            String auth = server.request("AUTH|" + user + "|" + password);
            System.out.println(format(auth));
            if (auth == null || !auth.startsWith("OK|")) {
                return;
            }
            System.out.println("Commands: an employee ID or name, then a date (yyyy-MM-dd, empty = today).");
            System.out.println("Type 'stats' for daily figures, 'raw' to send a protocol line, 'quit' to leave.");
            while (true) {
                System.out.print("\nEmployee> ");
                String emp = stdin.readLine();
                if (emp == null || emp.equalsIgnoreCase("quit") || emp.equalsIgnoreCase("exit")) {
                    break;
                }
                emp = emp.trim();
                if (emp.isEmpty()) {
                    continue;
                }
                String reply;
                if (emp.equalsIgnoreCase("stats")) {
                    System.out.print("Date (yyyy-MM-dd)> ");
                    String d = stdin.readLine();
                    reply = server.request("STATS|" + (d == null ? "" : d.trim()));
                } else if (emp.equalsIgnoreCase("raw")) {
                    System.out.print("Line> ");
                    reply = server.request(stdin.readLine());
                } else {
                    System.out.print("Date (yyyy-MM-dd, empty = today)> ");
                    String d = stdin.readLine();
                    reply = (d == null || d.isBlank()) ? server.request("TODAY|" + emp)
                            : server.request("LOOKUP|" + emp + "|" + d.trim());
                }
                if (reply == null) {
                    System.out.println("The server closed the connection.");
                    return;
                }
                System.out.println(format(reply));
            }
            System.out.println(format(server.request("QUIT")));
        } catch (java.net.ConnectException e) {
            System.err.println("Cannot connect to " + host + ":" + port + " - is the attendance server running?");
        }
    }

    /** Turns a protocol line into readable text. */
    static String format(String line) {
        if (line == null) {
            return "(connection closed)";
        }
        String[] f = line.split("\\|");
        switch (f[0]) {
            case "RESULT": {
                StringBuilder sb = new StringBuilder();
                sb.append(f[1]).append(" - ").append(f[2]).append(" (").append(f[3]).append(")\n");
                sb.append("  Date      : ").append(f[4]).append('\n');
                sb.append("  Status    : ").append(f[5]).append('\n');
                for (int i = 6; i < f.length - 1; i++) {
                    String[] kv = f[i].split("=", 2);
                    sb.append(String.format("  %-10s: %s%n", kv[0].replace('_', ' '), kv.length > 1 ? kv[1] : ""));
                }
                sb.append("  => ").append(f[f.length - 1]);
                return sb.toString();
            }
            case "ERROR":
                return "Error " + (f.length > 1 ? f[1] : "") + ": " + (f.length > 2 ? f[2] : "");
            default:
                return line.replace('|', ' ');
        }
    }
}
