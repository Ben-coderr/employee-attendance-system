package dz.pointage.tp6;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.io.PrintWriter;
import java.net.Socket;
import java.util.Scanner;

/** TP6 Part 1 - Student A: ChatClient [studentB_IP] [port]; type "exit" to leave. */
public class ChatClient {
    public static void main(String[] args) {
        String serverIP = args.length > 0 ? args[0] : "localhost";   // Student B's IP, e.g. 192.168.1.20
        int port = args.length > 1 ? Integer.parseInt(args[1]) : 5000;
        try (Socket socket = new Socket(serverIP, port);
             BufferedReader input = new BufferedReader(new InputStreamReader(socket.getInputStream()));
             PrintWriter output = new PrintWriter(socket.getOutputStream(), true);
             Scanner keyboard = new Scanner(System.in)) {
            System.out.println("Connected to server " + serverIP + ":" + port + "!");
            while (true) {
                System.out.print("Your message: ");
                String message = keyboard.nextLine();
                output.println(message);
                if (message.equalsIgnoreCase("exit")) {
                    break;
                }
                String response = input.readLine();
                if (response == null) {
                    System.out.println("Server disconnected.");
                    break;
                }
                System.out.println("Student B: " + response);
                if (response.equalsIgnoreCase("exit")) {
                    break;
                }
            }
        } catch (Exception e) {
            System.out.println("Connection error: " + e.getMessage());
        }
    }
}
