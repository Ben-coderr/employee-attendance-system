package dz.pointage.observer;

import dz.pointage.model.AttendanceEvent;

import java.io.PrintWriter;

/** Concrete observer: an HR dashboard connected through a TCP socket receives every event. */
public class HRObserver implements AttendanceObserver {

    private final PrintWriter output;

    public HRObserver(PrintWriter output) {
        this.output = output;
    }

    @Override
    public synchronized void update(AttendanceEvent event) {
        output.println(event.toWire());
    }

    @Override
    public boolean isConnected() {
        return !output.checkError();
    }
}
