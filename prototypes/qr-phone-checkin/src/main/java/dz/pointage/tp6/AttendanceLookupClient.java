package dz.pointage.tp6;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.io.PrintWriter;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.Scanner;

/**
 * TP6 Part 2 - Student A: asks whether an employee was present / late on a date.
 * Run: AttendanceLookupClient [studentB_IP] [port]; type "exit" as the name to quit.
 */
public class AttendanceLookupClient {
    public static void main(String[] args) {
        String serverIP = args.length > 0 ? args[0] : "localhost";
        int port = args.length > 1 ? Integer.parseInt(args[1]) : 5000;
        try (Socket socket = new Socket(serverIP, port);
             BufferedReader input = new BufferedReader(new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8));
             PrintWriter output = new PrintWriter(socket.getOutputStream(), true, StandardCharsets.UTF_8);
             Scanner keyboard = new Scanner(System.in)) {
            System.out.println("Connected to attendance server " + serverIP + ":" + port);
            while (true) {
                System.out.print("Employee name (e.g. Employee_001) or 'exit': ");
                String name = keyboard.nextLine().trim();
                if (name.equalsIgnoreCase("exit")) {
                    output.println("exit");
                    break;
                }
                System.out.print("Date (yyyy-MM-dd, e.g. 2026-10-14): ");
                String date = keyboard.nextLine().trim();
                output.println(name + "|" + date);
                String response = input.readLine();
                if (response == null) {
                    System.out.println("Server disconnected.");
                    break;
                }
                System.out.println("Server: " + response);
            }
        } catch (Exception e) {
            System.out.println("Connection error: " + e.getMessage());
        }
    }
}
