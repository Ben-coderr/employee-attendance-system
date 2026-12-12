package dz.pointage.observer;

import dz.pointage.model.AttendanceEvent;

/** Observer interface (TP7): every listener implements the same update contract. */
public interface AttendanceObserver {

    void update(AttendanceEvent event);

    /** A broken observer (closed socket) is removed by the subject. */
    default boolean isConnected() {
        return true;
    }
}
