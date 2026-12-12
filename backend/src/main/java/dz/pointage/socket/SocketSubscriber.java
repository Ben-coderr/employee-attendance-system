package dz.pointage.socket;

import dz.pointage.observer.AttendanceEvent;
import dz.pointage.observer.AttendanceObserver;
import dz.pointage.security.AppUserDetails;
import java.io.PrintWriter;

/**
 * Concrete observer created for each TCP client that sends SUBSCRIBE (the "HR client" of TP7).
 * It is attached to the Subject at runtime and detached when the client disconnects.
 */
public class SocketSubscriber implements AttendanceObserver {
    private final AppUserDetails user;
    private final PrintWriter out;

    public SocketSubscriber(AppUserDetails user, PrintWriter out) {
        this.user = user;
        this.out = out;
    }

    @Override
    public void update(AttendanceEvent event) {
        boolean visible = user.isCompanyWide()
                || (user.departmentScope() != null && user.departmentScope().equals(event.departmentId()));
        if (!visible) return;
        synchronized (out) {
            out.println(event.toSocketLine());
        }
    }

    @Override
    public String observerName() {
        return "SocketSubscriber(" + user.username() + ")";
    }
}
