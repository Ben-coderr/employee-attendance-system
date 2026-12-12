-- Reference data needed by every installation (no personal data here)

INSERT INTO roles (role_code, label, description) VALUES
 ('EMPLOYEE',     'Employee',            'Checks in/out, sees own history, submits correction requests'),
 ('DEPT_MANAGER', 'Department Manager',  'Monitors and reports on own department only'),
 ('HR_ASSISTANT', 'HR Assistant',        'Views attendance, reviews correction requests, corrects records when authorized'),
 ('HR_MANAGER',   'HR Manager',          'Full HR rights: employees, schedules, corrections, reports and exports'),
 ('IT_ADMIN',     'IT Administrator',    'User accounts, roles, workstations, data import, settings, audit logs'),
 ('MANAGEMENT',   'Company Management',  'Global dashboard, statistics and monthly reports (read only)');

INSERT INTO app_settings (setting_key, value, description) VALUES
 ('checkin.require_workstation', 'true',  'Accept check-in/check-out only from registered company workstations'),
 ('checkin.allowed_networks',    '127.0.0.0/8,10.0.0.0/8,172.16.0.0/12,192.168.0.0/16,::1/128',
                                          'Company networks (CIDR, comma separated) from which check-in is accepted'),
 ('checkin.early_window_minutes','120',   'How early before the scheduled start check-in opens'),
 ('attendance.close_after_minutes','120', 'Minutes after the scheduled end before a day is closed (absent / missing check-out)'),
 ('attendance.repeated_late_threshold','3','Late arrivals in one calendar month that trigger a repeated-lateness alert'),
 ('calendar.working_days',       'MON,TUE,WED,THU,FRI', 'Working days (the dataset covers Monday to Friday)'),
 ('system.live_since',           '',      'First day the live system records attendance (set automatically at first start)'),
 ('system.last_closed_date',     '',      'Last day closed by the day-close job');
