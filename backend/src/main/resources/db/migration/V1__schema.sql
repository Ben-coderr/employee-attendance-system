-- =====================================================================
-- Employee Attendance Management System - centralized MySQL 8 schema
-- TP5 rules implemented here (the application checks them too):
--   R1 every employee has a unique ID            -> employees PK
--   R2 every employee belongs to one department  -> employees.department_id NOT NULL FK
--   R3 every employee has one work schedule      -> employees.schedule_id NOT NULL FK
--   R4 an employee may have many attendance rows -> attendance_records.employee_id FK (1..*)
--   R5 every record belongs to one employee      -> attendance_records.employee_id NOT NULL
--   R6 departure cannot be earlier than arrival  -> chk_rec_departure_after_arrival
--   R7 no duplicate check-in per employee/date/shift -> uq_rec_employee_day_shift
--   R8 every correction records who made it      -> attendance_corrections.corrected_by NOT NULL
-- Times are stored as company local time (app.zone, default Africa/Algiers).
-- Full DATETIME values (not TIME) make overnight shifts possible.
-- =====================================================================

CREATE TABLE roles (
    role_code    VARCHAR(20)  PRIMARY KEY,
    label        VARCHAR(60)  NOT NULL,
    description  VARCHAR(255) NOT NULL
) ENGINE=InnoDB;

CREATE TABLE departments (
    department_id        VARCHAR(10)  PRIMARY KEY,
    name                 VARCHAR(100) NOT NULL,
    manager_employee_id  VARCHAR(10)  NULL,
    created_at           DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at           DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    CONSTRAINT uq_department_name UNIQUE (name),
    CONSTRAINT chk_department_id CHECK (department_id REGEXP '^[A-Z0-9-]{2,10}$')
) ENGINE=InnoDB;

-- A work schedule is a shift definition. Attendance rows copy the schedule used that day,
-- so changing an employee's schedule later never rewrites history.
CREATE TABLE work_schedules (
    schedule_id      VARCHAR(20)  PRIMARY KEY,
    name             VARCHAR(100) NOT NULL,
    start_time       TIME         NOT NULL,
    end_time         TIME         NOT NULL,
    planned_hours    DECIMAL(4,2) NOT NULL,
    grace_minutes    INT          NOT NULL DEFAULT 0,
    crosses_midnight BOOLEAN AS (end_time <= start_time) STORED,
    active           BOOLEAN      NOT NULL DEFAULT TRUE,
    created_at       DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at       DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    CONSTRAINT chk_schedule_hours CHECK (planned_hours > 0 AND planned_hours <= 16),
    CONSTRAINT chk_schedule_grace CHECK (grace_minutes BETWEEN 0 AND 60)
) ENGINE=InnoDB;

CREATE TABLE employees (
    employee_id            VARCHAR(10)  PRIMARY KEY,                 -- R1
    full_name              VARCHAR(120) NOT NULL,
    department_id          VARCHAR(10)  NOT NULL,                    -- R2
    job_title              VARCHAR(100) NOT NULL,
    employment_type        VARCHAR(20)  NOT NULL,
    schedule_id            VARCHAR(20)  NOT NULL,                    -- R3
    hire_date              DATE         NOT NULL,
    status                 VARCHAR(10)  NOT NULL DEFAULT 'ACTIVE',
    -- personal data, AES-256-GCM encrypted by the application (Base64 ciphertext)
    commute_distance_enc   VARCHAR(255) NULL,
    transport_mode_enc     VARCHAR(255) NULL,
    phone_enc              VARCHAR(255) NULL,
    -- the workbook's attendance_code_demo is never stored in clear: BCrypt hash only
    attendance_code_hash   VARCHAR(100) NULL,
    source                 VARCHAR(20)  NOT NULL DEFAULT 'APP',
    version                INT          NOT NULL DEFAULT 0,
    created_at             DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at             DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    CONSTRAINT fk_emp_department FOREIGN KEY (department_id) REFERENCES departments(department_id),
    CONSTRAINT fk_emp_schedule   FOREIGN KEY (schedule_id)   REFERENCES work_schedules(schedule_id),
    CONSTRAINT chk_emp_id     CHECK (employee_id REGEXP '^[A-Z][0-9A-Z]{2,9}$'),
    CONSTRAINT chk_emp_status CHECK (status IN ('ACTIVE','INACTIVE')),
    CONSTRAINT chk_emp_type   CHECK (employment_type IN ('Permanent','Fixed-term','Part-time','Intern','Contractor')),
    CONSTRAINT chk_emp_source CHECK (source IN ('APP','EXCEL_IMPORT')),
    INDEX ix_emp_department (department_id),
    INDEX ix_emp_name (full_name)
) ENGINE=InnoDB;

ALTER TABLE departments
    ADD CONSTRAINT fk_dept_manager FOREIGN KEY (manager_employee_id) REFERENCES employees(employee_id) ON DELETE SET NULL;

CREATE TABLE user_accounts (
    user_id               BIGINT       AUTO_INCREMENT PRIMARY KEY,
    username              VARCHAR(50)  NOT NULL,
    email                 VARCHAR(120) NULL,
    password_hash         VARCHAR(100) NOT NULL,                     -- BCrypt, never plaintext
    role_code             VARCHAR(20)  NOT NULL,
    employee_id           VARCHAR(10)  NULL,
    active                BOOLEAN      NOT NULL DEFAULT TRUE,
    must_change_password  BOOLEAN      NOT NULL DEFAULT FALSE,
    failed_attempts       INT          NOT NULL DEFAULT 0,
    locked_until          DATETIME     NULL,
    last_login_at         DATETIME     NULL,
    created_at            DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at            DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    CONSTRAINT uq_user_username UNIQUE (username),
    CONSTRAINT uq_user_email    UNIQUE (email),
    CONSTRAINT uq_user_employee UNIQUE (employee_id),                -- one account per employee
    CONSTRAINT fk_user_role     FOREIGN KEY (role_code)   REFERENCES roles(role_code),
    CONSTRAINT fk_user_employee FOREIGN KEY (employee_id) REFERENCES employees(employee_id),
    CONSTRAINT chk_user_hash    CHECK (password_hash LIKE '$2%' AND CHAR_LENGTH(password_hash) = 60),
    CONSTRAINT chk_user_name    CHECK (username REGEXP '^[a-z0-9._-]{3,50}$')
) ENGINE=InnoDB;

-- "Remember me" tokens (Spring Security persistent token scheme: series + hashed rotation)
CREATE TABLE persistent_logins (
    username  VARCHAR(64) NOT NULL,
    series    VARCHAR(64) PRIMARY KEY,
    token     VARCHAR(64) NOT NULL,
    last_used TIMESTAMP   NOT NULL
) ENGINE=InnoDB;

-- Registered company PCs: the only places where check-in / check-out is accepted
CREATE TABLE workstations (
    workstation_id        BIGINT       AUTO_INCREMENT PRIMARY KEY,
    name                  VARCHAR(60)  NOT NULL,
    location              VARCHAR(120) NULL,
    token_hash            CHAR(64)     NOT NULL,                     -- SHA-256 of the browser token
    assigned_employee_id  VARCHAR(10)  NULL,                         -- personal PC: only this employee
    active                BOOLEAN      NOT NULL DEFAULT TRUE,
    registered_by         BIGINT       NOT NULL,
    registered_at         DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    last_seen_at          DATETIME     NULL,
    last_ip               VARCHAR(45)  NULL,
    CONSTRAINT uq_ws_name  UNIQUE (name),
    CONSTRAINT uq_ws_token UNIQUE (token_hash),
    CONSTRAINT fk_ws_employee FOREIGN KEY (assigned_employee_id) REFERENCES employees(employee_id),
    CONSTRAINT fk_ws_registered_by FOREIGN KEY (registered_by) REFERENCES user_accounts(user_id)
) ENGINE=InnoDB;

CREATE TABLE import_batches (
    batch_id          BIGINT       AUTO_INCREMENT PRIMARY KEY,
    file_name         VARCHAR(255) NOT NULL,
    file_sha256       CHAR(64)     NOT NULL,
    status            VARCHAR(20)  NOT NULL,
    forced            BOOLEAN      NOT NULL DEFAULT FALSE,
    departments_count INT          NOT NULL DEFAULT 0,
    schedules_count   INT          NOT NULL DEFAULT 0,
    employees_count   INT          NOT NULL DEFAULT 0,
    records_count     INT          NOT NULL DEFAULT 0,
    records_skipped   INT          NOT NULL DEFAULT 0,
    errors_count      INT          NOT NULL DEFAULT 0,
    warnings_count    INT          NOT NULL DEFAULT 0,
    summary           TEXT         NULL,
    imported_by       BIGINT       NULL,
    started_at        DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    finished_at       DATETIME     NULL,
    CONSTRAINT chk_batch_status CHECK (status IN ('RUNNING','COMPLETED','FAILED','REJECTED')),
    CONSTRAINT fk_batch_user FOREIGN KEY (imported_by) REFERENCES user_accounts(user_id),
    INDEX ix_batch_hash (file_sha256)
) ENGINE=InnoDB;

CREATE TABLE import_issues (
    issue_id    BIGINT       AUTO_INCREMENT PRIMARY KEY,
    batch_id    BIGINT       NOT NULL,
    sheet       VARCHAR(40)  NOT NULL,
    row_no      INT          NULL,
    field       VARCHAR(60)  NULL,
    severity    VARCHAR(10)  NOT NULL,
    code        VARCHAR(40)  NOT NULL,
    message     VARCHAR(500) NOT NULL,
    raw_value   VARCHAR(255) NULL,
    CONSTRAINT fk_issue_batch FOREIGN KEY (batch_id) REFERENCES import_batches(batch_id) ON DELETE CASCADE,
    CONSTRAINT chk_issue_severity CHECK (severity IN ('ERROR','WARNING','INFO')),
    INDEX ix_issue_batch (batch_id, severity)
) ENGINE=InnoDB;

CREATE TABLE attendance_records (
    record_id               BIGINT       AUTO_INCREMENT PRIMARY KEY,
    legacy_attendance_id    VARCHAR(20)  NULL,                       -- attendance_id from the workbook
    employee_id             VARCHAR(10)  NOT NULL,                   -- R5
    work_date               DATE         NOT NULL,                   -- the day the shift starts
    schedule_id             VARCHAR(20)  NOT NULL,                   -- shift used that day
    scheduled_start         DATETIME     NOT NULL,
    scheduled_end           DATETIME     NOT NULL,
    arrival_time            DATETIME     NULL,                       -- NULL = no arrival (never invented)
    departure_time          DATETIME     NULL,                       -- NULL = no departure (never invented)
    status                  VARCHAR(20)  NOT NULL,
    late_minutes            INT          NULL,                       -- NULL when there is no arrival
    early_leave_minutes     INT          NULL,                       -- NULL when there is no departure
    worked_minutes          INT          NULL,                       -- NULL unless both timestamps exist
    legacy_status           VARCHAR(30)  NULL,
    legacy_worked_hours     DECIMAL(5,2) NULL,                       -- kept for audit, never used for payroll
    source                  VARCHAR(20)  NOT NULL,
    checkin_workstation_id  BIGINT       NULL,
    checkout_workstation_id BIGINT       NULL,
    import_batch_id         BIGINT       NULL,
    is_corrected            BOOLEAN      NOT NULL DEFAULT FALSE,
    version                 INT          NOT NULL DEFAULT 0,         -- optimistic locking
    created_at              DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at              DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    CONSTRAINT uq_rec_legacy UNIQUE (legacy_attendance_id),
    CONSTRAINT uq_rec_employee_day_shift UNIQUE (employee_id, work_date, schedule_id),   -- R7
    CONSTRAINT fk_rec_employee FOREIGN KEY (employee_id) REFERENCES employees(employee_id),  -- R4/R5
    CONSTRAINT fk_rec_schedule FOREIGN KEY (schedule_id) REFERENCES work_schedules(schedule_id),
    CONSTRAINT fk_rec_ws_in  FOREIGN KEY (checkin_workstation_id)  REFERENCES workstations(workstation_id),
    CONSTRAINT fk_rec_ws_out FOREIGN KEY (checkout_workstation_id) REFERENCES workstations(workstation_id),
    CONSTRAINT fk_rec_batch  FOREIGN KEY (import_batch_id) REFERENCES import_batches(batch_id),
    CONSTRAINT chk_rec_departure_after_arrival                                              -- R6
        CHECK (departure_time IS NULL OR (arrival_time IS NOT NULL AND departure_time >= arrival_time)),
    CONSTRAINT chk_rec_status CHECK (status IN ('PRESENT','LATE','ABSENT','MISSING_CHECKOUT','IN_PROGRESS')),
    CONSTRAINT chk_rec_absent_has_no_times CHECK (status <> 'ABSENT' OR (arrival_time IS NULL AND departure_time IS NULL)),
    CONSTRAINT chk_rec_present_has_arrival CHECK (status = 'ABSENT' OR arrival_time IS NOT NULL),
    CONSTRAINT chk_rec_missing_checkout CHECK (status NOT IN ('MISSING_CHECKOUT','IN_PROGRESS') OR departure_time IS NULL),
    CONSTRAINT chk_rec_minutes CHECK ((late_minutes IS NULL OR late_minutes >= 0)
                                  AND (early_leave_minutes IS NULL OR early_leave_minutes >= 0)
                                  AND (worked_minutes IS NULL OR worked_minutes >= 0)),
    CONSTRAINT chk_rec_shift CHECK (scheduled_end > scheduled_start),
    CONSTRAINT chk_rec_source CHECK (source IN ('EXCEL_IMPORT','WEB_CHECKIN','HR_CORRECTION','SYSTEM_CLOSE')),
    INDEX ix_rec_date_status (work_date, status),
    INDEX ix_rec_employee_date (employee_id, work_date)
) ENGINE=InnoDB;

CREATE TABLE correction_requests (
    request_id           BIGINT       AUTO_INCREMENT PRIMARY KEY,
    employee_id          VARCHAR(10)  NOT NULL,
    record_id            BIGINT       NULL,
    work_date            DATE         NOT NULL,
    requested_arrival    DATETIME     NULL,
    requested_departure  DATETIME     NULL,
    reason               VARCHAR(1000) NOT NULL,
    status               VARCHAR(12)  NOT NULL DEFAULT 'PENDING',
    submitted_by         BIGINT       NOT NULL,
    submitted_at         DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    reviewed_by          BIGINT       NULL,
    review_comment       VARCHAR(1000) NULL,
    reviewed_at          DATETIME     NULL,
    version              INT          NOT NULL DEFAULT 0,
    CONSTRAINT fk_req_employee FOREIGN KEY (employee_id) REFERENCES employees(employee_id),
    CONSTRAINT fk_req_record   FOREIGN KEY (record_id)   REFERENCES attendance_records(record_id),
    CONSTRAINT fk_req_submitter FOREIGN KEY (submitted_by) REFERENCES user_accounts(user_id),
    CONSTRAINT fk_req_reviewer FOREIGN KEY (reviewed_by)  REFERENCES user_accounts(user_id),
    CONSTRAINT chk_req_status CHECK (status IN ('PENDING','APPROVED','REJECTED','CANCELLED')),
    CONSTRAINT chk_req_reason CHECK (CHAR_LENGTH(TRIM(reason)) >= 10),
    CONSTRAINT chk_req_times  CHECK (requested_departure IS NULL OR requested_arrival IS NULL OR requested_departure >= requested_arrival),
    CONSTRAINT chk_req_review CHECK (status NOT IN ('APPROVED','REJECTED') OR (reviewed_by IS NOT NULL AND reviewed_at IS NOT NULL)),
    INDEX ix_req_status (status, submitted_at),
    INDEX ix_req_employee (employee_id, submitted_at)
) ENGINE=InnoDB;

-- Correction history: the original values are kept forever (R8 + "preserve original values")
CREATE TABLE attendance_corrections (
    correction_id     BIGINT        AUTO_INCREMENT PRIMARY KEY,
    record_id         BIGINT        NOT NULL,
    request_id        BIGINT        NULL,
    old_arrival       DATETIME      NULL,
    old_departure     DATETIME      NULL,
    old_status        VARCHAR(20)   NOT NULL,
    old_late_minutes  INT           NULL,
    new_arrival       DATETIME      NULL,
    new_departure     DATETIME      NULL,
    new_status        VARCHAR(20)   NOT NULL,
    new_late_minutes  INT           NULL,
    reason            VARCHAR(1000) NOT NULL,
    corrected_by      BIGINT        NOT NULL,                         -- R8
    corrected_at      DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_corr_record  FOREIGN KEY (record_id)    REFERENCES attendance_records(record_id),
    CONSTRAINT fk_corr_request FOREIGN KEY (request_id)   REFERENCES correction_requests(request_id),
    CONSTRAINT fk_corr_user    FOREIGN KEY (corrected_by) REFERENCES user_accounts(user_id),
    CONSTRAINT chk_corr_reason CHECK (CHAR_LENGTH(TRIM(reason)) >= 5),
    INDEX ix_corr_record (record_id)
) ENGINE=InnoDB;

CREATE TABLE notifications (
    notification_id    BIGINT       AUTO_INCREMENT PRIMARY KEY,
    recipient_user_id  BIGINT       NOT NULL,
    type               VARCHAR(40)  NOT NULL,
    severity           VARCHAR(10)  NOT NULL DEFAULT 'INFO',
    title              VARCHAR(150) NOT NULL,
    message            VARCHAR(1000) NOT NULL,
    link               VARCHAR(255) NULL,
    is_read            BOOLEAN      NOT NULL DEFAULT FALSE,
    created_at         DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    read_at            DATETIME     NULL,
    CONSTRAINT fk_notif_user FOREIGN KEY (recipient_user_id) REFERENCES user_accounts(user_id) ON DELETE CASCADE,
    CONSTRAINT chk_notif_severity CHECK (severity IN ('INFO','SUCCESS','WARNING','DANGER')),
    INDEX ix_notif_recipient (recipient_user_id, is_read, created_at)
) ENGINE=InnoDB;

CREATE TABLE audit_logs (
    audit_id        BIGINT       AUTO_INCREMENT PRIMARY KEY,
    occurred_at     DATETIME(3)  NOT NULL,
    actor_user_id   BIGINT       NULL,
    actor_username  VARCHAR(50)  NOT NULL,
    action          VARCHAR(40)  NOT NULL,
    entity_type     VARCHAR(40)  NULL,
    entity_id       VARCHAR(40)  NULL,
    details         VARCHAR(2000) NULL,
    ip_address      VARCHAR(45)  NULL,
    prev_hash       CHAR(64)     NOT NULL,
    row_hash        CHAR(64)     NOT NULL,
    INDEX ix_audit_time (occurred_at),
    INDEX ix_audit_action (action, occurred_at),
    INDEX ix_audit_entity (entity_type, entity_id)
) ENGINE=InnoDB;

CREATE TABLE app_settings (
    setting_key  VARCHAR(60)  PRIMARY KEY,
    value        VARCHAR(255) NOT NULL,
    description  VARCHAR(255) NOT NULL,
    updated_by   VARCHAR(50)  NULL,
    updated_at   DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP
) ENGINE=InnoDB;

-- ---------------------------------------------------------------------
-- Triggers
-- ---------------------------------------------------------------------

-- Audit log: hash chain, so any later edit made directly in the database is detectable.
-- The chain head lives in a one-row table: its row lock serializes concurrent inserts (MySQL forbids a
-- trigger from locking its own table), so the chain never forks.
CREATE TABLE audit_chain_head (
    id         TINYINT  PRIMARY KEY,
    last_hash  CHAR(64) NOT NULL,
    CONSTRAINT chk_head_single CHECK (id = 1)
) ENGINE=InnoDB;
INSERT INTO audit_chain_head (id, last_hash) VALUES (1, REPEAT('0', 64));

CREATE TRIGGER trg_audit_chain BEFORE INSERT ON audit_logs
FOR EACH ROW
BEGIN
    DECLARE v_prev CHAR(64);
    SELECT last_hash INTO v_prev FROM audit_chain_head WHERE id = 1 FOR UPDATE;
    SET NEW.prev_hash = v_prev;
    SET NEW.row_hash = SHA2(CONCAT_WS('|', NEW.prev_hash, DATE_FORMAT(NEW.occurred_at, '%Y-%m-%d %H:%i:%s.%f'),
                                      NEW.actor_username, NEW.action, IFNULL(NEW.entity_type, ''),
                                      IFNULL(NEW.entity_id, ''), IFNULL(NEW.details, '')), 256);
    UPDATE audit_chain_head SET last_hash = NEW.row_hash WHERE id = 1;
END;

CREATE TRIGGER trg_audit_no_update BEFORE UPDATE ON audit_logs
FOR EACH ROW
BEGIN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'AUDIT_APPEND_ONLY: audit_logs rows cannot be modified';
END;

CREATE TRIGGER trg_audit_no_delete BEFORE DELETE ON audit_logs
FOR EACH ROW
BEGIN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'AUDIT_APPEND_ONLY: audit_logs rows cannot be deleted';
END;

-- Correction history is append-only too: original values can never be rewritten
CREATE TRIGGER trg_corr_no_update BEFORE UPDATE ON attendance_corrections
FOR EACH ROW
BEGIN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'CORRECTION_HISTORY_APPEND_ONLY: corrections cannot be modified';
END;

CREATE TRIGGER trg_corr_no_delete BEFORE DELETE ON attendance_corrections
FOR EACH ROW
BEGIN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'CORRECTION_HISTORY_APPEND_ONLY: corrections cannot be deleted';
END;

-- Attendance rows are never deleted (corrections are updates with history)
CREATE TRIGGER trg_rec_no_delete BEFORE DELETE ON attendance_records
FOR EACH ROW
BEGIN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'ATTENDANCE_NO_DELETE: attendance records cannot be deleted';
END;

-- R8 at database level: an existing record whose times change must get a history row in the same
-- transaction. The application sets @correction_allowed = 1 only inside its correction transaction.
CREATE TRIGGER trg_rec_guard_update BEFORE UPDATE ON attendance_records
FOR EACH ROW
BEGIN
    IF (NOT (OLD.arrival_time <=> NEW.arrival_time)
        OR (OLD.departure_time IS NOT NULL AND NOT (OLD.departure_time <=> NEW.departure_time)))
       AND IFNULL(@correction_allowed, 0) <> 1 THEN
        SIGNAL SQLSTATE '45000'
            SET MESSAGE_TEXT = 'CORRECTION_REQUIRED: recorded times can only change through an authorized correction';
    END IF;
    SET NEW.version = OLD.version + 1;
END;

-- ---------------------------------------------------------------------
-- Reporting view: one row per record with independent flags
-- ---------------------------------------------------------------------
CREATE VIEW v_attendance AS
SELECT r.record_id, r.employee_id, e.full_name, e.department_id, d.name AS department_name,
       r.work_date, r.schedule_id, r.scheduled_start, r.scheduled_end,
       r.arrival_time, r.departure_time, r.status,
       r.late_minutes, r.early_leave_minutes, r.worked_minutes,
       (r.arrival_time IS NOT NULL)                        AS is_present,
       (COALESCE(r.late_minutes, 0) > 0)                   AS is_late,
       (r.status = 'ABSENT')                               AS is_absent,
       (r.status = 'MISSING_CHECKOUT')                     AS is_missing_checkout,
       (COALESCE(r.early_leave_minutes, 0) > 0)            AS is_early_leave,
       r.source, r.is_corrected, r.legacy_status
FROM attendance_records r
JOIN employees e   ON e.employee_id = r.employee_id
JOIN departments d ON d.department_id = e.department_id;
