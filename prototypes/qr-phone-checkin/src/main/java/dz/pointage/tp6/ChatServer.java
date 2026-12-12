package dz.pointage.tp6;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.io.PrintWriter;
import java.net.ServerSocket;
import java.net.Socket;
import java.util.Scanner;

/** TP6 Part 1 - Student B: waits on port 5000, reads a message, types a reply, until "exit". */
public class ChatServer {
    public static void main(String[] args) {
        int port = args.length > 0 ? Integer.parseInt(args[0]) : 5000;
        try (ServerSocket serverSocket = new ServerSocket(port)) {
            System.out.println("Server started on port " + port + "...");
            System.out.println("Waiting for a client...");
            try (Socket socket = serverSocket.accept();
                 BufferedReader input = new BufferedReader(new InputStreamReader(socket.getInputStream()));
                 PrintWriter output = new PrintWriter(socket.getOutputStream(), true);
                 Scanner keyboard = new Scanner(System.in)) {
                System.out.println("Client connected from " + socket.getInetAddress().getHostAddress() + "!");
                String message;
                while ((message = input.readLine()) != null) {
                    if (message.equalsIgnoreCase("exit")) {
                        System.out.println("Client disconnected.");
                        break;
                    }
                    System.out.println("Student A: " + message);
                    System.out.print("Your response: ");
                    String response = keyboard.nextLine();
                    output.println(response);
                    if (response.equalsIgnoreCase("exit")) {
                        break;
                    }
                }
            }
        } catch (Exception e) {
            System.out.println("Server error: " + e.getMessage());
        }
    }
}
