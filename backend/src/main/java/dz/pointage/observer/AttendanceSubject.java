package dz.pointage.observer;

import java.util.List;

/** Subject of the Observer design pattern: keeps a list of observers and notifies them. */
public interface AttendanceSubject {
    void attach(AttendanceObserver observer);

    void detach(AttendanceObserver observer);

    void notifyObservers(AttendanceEvent event);

    List<AttendanceObserver> observers();
}
