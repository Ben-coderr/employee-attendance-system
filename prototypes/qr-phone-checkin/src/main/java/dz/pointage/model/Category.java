package dz.pointage.model;

/** Kind of event pushed to the observers. */
public enum Category {
    /** A valid check-in / check-out. */
    ATTENDANCE,
    /** A rejected or suspicious action: rogue phone, replayed QR, remote-desktop session... */
    ALERT,
    /** An administrative action: device enrolment or revocation. */
    ADMIN
}
