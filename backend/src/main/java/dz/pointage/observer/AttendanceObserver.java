package dz.pointage.observer;

/** Observer of the Observer design pattern (TP7): reacts to attendance events. */
public interface AttendanceObserver {

    void update(AttendanceEvent event);

    /** Name shown in logs and in the documentation. */
    default String observerName() {
        return getClass().getSimpleName();
    }
}
