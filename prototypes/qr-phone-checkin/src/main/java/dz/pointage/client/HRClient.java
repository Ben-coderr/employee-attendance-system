package dz.pointage.client;

import dz.pointage.server.AttendanceServer.Args;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.io.PrintWriter;
import java.net.Socket;
import java.nio.charset.StandardCharsets;

/**
 * TP7 HR application: registers as an observer (ROLE|HR) and prints every notification.
 * With --dept D06 it registers as a department manager instead (ROLE|MANAGER|D06, FR-08).
 */
public class HRClient {
    public static void main(String[] args) {
        Args a = new Args(args);
        String host = a.text("--host", "localhost");
        int port = a.integer("--port", 5000);
        String dept = a.text("--dept", null);
        String role = dept == null ? "ROLE|HR" : "ROLE|MANAGER|" + dept;
        try (Socket socket = new Socket(host, port);
             BufferedReader input = new BufferedReader(new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8));
             PrintWriter output = new PrintWriter(socket.getOutputStream(), true, StandardCharsets.UTF_8)) {
            output.println(role);
            System.out.println(input.readLine());
            System.out.println("Waiting for attendance notifications...");
            String notification;
            while ((notification = input.readLine()) != null) {
                System.out.println();
                System.out.println("NEW " + (notification.contains("|ALERT") ? "SECURITY ALERT" : "NOTIFICATION") + ":");
                System.out.println(notification);
            }
            System.out.println("Server disconnected.");
        } catch (Exception e) {
            System.out.println("HR connection error: " + e.getMessage());
        }
    }
}
