package dz.pointage.client;

/** Department manager dashboard (FR-08): ManagerClient --dept D06 receives only department D06. */
public class ManagerClient {
    public static void main(String[] args) {
        boolean hasDept = java.util.Arrays.asList(args).contains("--dept");
        if (!hasDept) {
            System.out.println("Usage: ManagerClient --dept <departmentId> [--host localhost] [--port 5000]");
            return;
        }
        HRClient.main(args);
    }
}
