-- Leave requests (TD1 SRS template, F1: "an employee submits a leave request using a form").
-- An APPROVED leave day is not an absence: the day close records nothing for that employee.
CREATE TABLE leave_requests (
    leave_id        BIGINT        NOT NULL AUTO_INCREMENT PRIMARY KEY,
    employee_id     VARCHAR(10)   NOT NULL,
    leave_type      VARCHAR(12)   NOT NULL,
    start_date      DATE          NOT NULL,
    end_date        DATE          NOT NULL,
    reason          VARCHAR(1000) NULL,
    status          VARCHAR(12)   NOT NULL DEFAULT 'PENDING',
    submitted_by    BIGINT        NOT NULL,
    submitted_at    DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP,
    reviewed_by     BIGINT        NULL,
    review_comment  VARCHAR(1000) NULL,
    reviewed_at     DATETIME      NULL,
    version         INT           NOT NULL DEFAULT 0,
    CONSTRAINT fk_leave_employee  FOREIGN KEY (employee_id)  REFERENCES employees(employee_id),
    CONSTRAINT fk_leave_submitter FOREIGN KEY (submitted_by) REFERENCES user_accounts(user_id),
    CONSTRAINT fk_leave_reviewer  FOREIGN KEY (reviewed_by)  REFERENCES user_accounts(user_id),
    CONSTRAINT chk_leave_type   CHECK (leave_type IN ('ANNUAL','SICK','TRAINING','UNPAID','OTHER')),
    CONSTRAINT chk_leave_status CHECK (status IN ('PENDING','APPROVED','REJECTED','CANCELLED')),
    CONSTRAINT chk_leave_dates  CHECK (end_date >= start_date),
    CONSTRAINT chk_leave_review CHECK (status NOT IN ('APPROVED','REJECTED') OR (reviewed_by IS NOT NULL AND reviewed_at IS NOT NULL)),
    INDEX ix_leave_employee (employee_id, start_date),
    INDEX ix_leave_status (status, submitted_at),
    INDEX ix_leave_period (start_date, end_date)
) ENGINE=InnoDB;
