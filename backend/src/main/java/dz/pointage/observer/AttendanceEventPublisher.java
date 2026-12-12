package dz.pointage.observer;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * Concrete Subject. The business services only call {@link #publish}; they never know who listens
 * (no hard-coded "notify HR, then notify the manager..." inside the attendance code).
 *
 * <p>Every Spring bean implementing {@link AttendanceObserver} is attached at start-up; the TCP server
 * attaches and detaches its observer at runtime. Events raised inside a database transaction are
 * delivered only after the commit, so nobody is notified of a change that was rolled back.
 */
@Component
public class AttendanceEventPublisher implements AttendanceSubject {
    private static final Logger log = LoggerFactory.getLogger(AttendanceEventPublisher.class);
    private final List<AttendanceObserver> observers = new CopyOnWriteArrayList<>();

    public AttendanceEventPublisher(List<AttendanceObserver> initialObservers) {
        initialObservers.forEach(this::attach);
    }

    @Override
    public void attach(AttendanceObserver observer) {
        if (!observers.contains(observer)) {
            observers.add(observer);
            log.info("Observer attached: {}", observer.observerName());
        }
    }

    @Override
    public void detach(AttendanceObserver observer) {
        observers.remove(observer);
    }

    @Override
    public List<AttendanceObserver> observers() {
        return List.copyOf(observers);
    }

    /** Publishes now, or right after the current transaction commits. */
    public void publish(AttendanceEvent event) {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    notifyObservers(event);
                }
            });
        } else {
            notifyObservers(event);
        }
    }

    @Override
    public void notifyObservers(AttendanceEvent event) {
        for (AttendanceObserver o : observers) {
            try {
                o.update(event);
            } catch (RuntimeException e) {
                // one failing observer must not stop the others
                log.warn("Observer {} failed on {}: {}", o.observerName(), event.type(), e.getMessage());
            }
        }
    }
}
