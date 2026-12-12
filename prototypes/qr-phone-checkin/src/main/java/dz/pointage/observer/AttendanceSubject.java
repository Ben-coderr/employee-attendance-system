package dz.pointage.observer;

import dz.pointage.model.AttendanceEvent;

/** Subject side of the Observer pattern, implemented by the AttendanceServer. */
public interface AttendanceSubject {

    void registerObserver(AttendanceObserver observer);

    void removeObserver(AttendanceObserver observer);

    void notifyObservers(AttendanceEvent event);
}
