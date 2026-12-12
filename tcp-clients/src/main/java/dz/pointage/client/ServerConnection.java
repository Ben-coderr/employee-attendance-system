package dz.pointage.client;

import java.io.BufferedReader;
import java.io.Closeable;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.io.PrintWriter;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.nio.charset.StandardCharsets;

/** One TCP connection to the attendance server: one UTF-8 text line per message. */
final class ServerConnection implements Closeable {
    private final Socket socket;
    private final BufferedReader in;
    private final PrintWriter out;

    ServerConnection(String host, int port) throws IOException {
        socket = new Socket();
        socket.connect(new InetSocketAddress(host, port), 5000);
        in = new BufferedReader(new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8));
        out = new PrintWriter(new OutputStreamWriter(socket.getOutputStream(), StandardCharsets.UTF_8), true);
    }

    void send(String line) {
        out.println(line);
    }

    /** Next line from the server, or null when the server closed the connection. */
    String readLine() throws IOException {
        return in.readLine();
    }

    String request(String line) throws IOException {
        send(line);
        return readLine();
    }

    @Override
    public void close() throws IOException {
        socket.close();
    }

    static String host(String[] args) {
        return args.length > 0 ? args[0] : System.getProperty("server.host", "localhost");
    }

    static int port(String[] args) {
        return Integer.parseInt(args.length > 1 ? args[1] : System.getProperty("server.port", "5000"));
    }

    /** Reads a password without echo when a console is available. */
    static String readPassword(BufferedReader stdin, String prompt) throws IOException {
        if (System.console() != null) {
            char[] p = System.console().readPassword(prompt);
            return p == null ? "" : new String(p);
        }
        System.out.print(prompt);
        String line = stdin.readLine();
        return line == null ? "" : line;
    }
}
