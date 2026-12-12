package dz.pointage.client;

import dz.pointage.server.AttendanceServer.Args;

import java.util.Scanner;

/**
 * TP7 employee application: sends CHECKIN|employeeId|HH:mm and prints the server response.
 * Run: EmployeeClient [--host localhost] [--port 5000]
 */
public class EmployeeClient {
    public static void main(String[] args) {
        Args a = new Args(args);
        String host = a.text("--host", "localhost");
        int port = a.integer("--port", 5000);
        try (Scanner keyboard = new Scanner(System.in)) {
            System.out.println("Employee Attendance Application");
            System.out.print("Enter Employee ID (e.g. E0001): ");
            String employeeId = keyboard.nextLine().trim();
            System.out.print("Enter Arrival Time (HH:mm): ");
            String arrivalTime = keyboard.nextLine().trim();
            String response = Net.request(host, port, "CHECKIN|" + employeeId + "|" + arrivalTime);
            System.out.println();
            System.out.println("SERVER RESPONSE:");
            System.out.println(response);
        } catch (Exception e) {
            System.out.println("Connection error: " + e.getMessage());
        }
    }
}
