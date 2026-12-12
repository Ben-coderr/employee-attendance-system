# 11. Excel dataset analysis (TP5)

Source: `data/Attendance_Dataset.xlsx` (copy of the course file). The ReadMe sheet states that the data is
**synthetic**: it is used to build and test the system, not to judge real employees.

![Dataset profile](diagrams/dataset_profile.png)

## 11.1 Sheets

| Sheet | Rows | Role |
|---|---:|---|
| ReadMe | 8 | Population, period, purpose, caveats |
| Employees | 240 | One row per employee (14 columns) |
| Attendance | 5 214 | One row per employee per weekday (12 columns) |
| Departments | 12 | D01-D12 |
| WorkSchedules | 4 | DAY-0800 (08:00-16:00), DAY-0830 (08:30-16:30), SHIFT-0600 (06:00-14:00), SHIFT-1400 (14:00-22:00) |
| DataDictionary | 21 | Meaning of the fields |

Period: Monday 5 October to Tuesday 3 November 2026, Monday to Friday only (22 working days). 237 active employees,
3 inactive (E0065, E0092, E0146) with no attendance rows.

## 11.2 Keys and integrity

Primary keys are unique (employee_id, attendance_id, department_id, work_schedule_id); no orphan foreign key;
no duplicate (employee_id, attendance_date). No departure before arrival, no record on a weekend, before hiring or for
an inactive employee. Late minutes, early-leave minutes and worked hours agree with the times.

## 11.3 Statuses and missing values

| Status | Days | Share |
|---|---:|---:|
| Present | 3 965 | 76.0 % |
| Late | 1 030 | 19.8 % |
| Absent | 133 | 2.6 % |
| Missing departure | 86 | 1.6 % |

| Column | Blank | Explanation |
|---|---:|---|
| actual_arrival | 133 | The 133 absences |
| actual_departure | 219 | 133 absences + 86 missing departures |
| worked_hours | 86 | Missing departures: unknown, **not 0** |

**Hidden lateness**: 19 "Missing departure" days are also late (late_minutes > 0). With one status column, these
lateness cases disappear from any report that filters on "Late". The system stores status and lateness separately:
1 049 late days in total (1 030 + 19).

## 11.4 Indicators (whole period)

Attendance rate 97.4 % (5 081 of 5 214 days with an arrival), late rate 20.1 %, absence rate 2.6 %, average lateness
9.5 minutes (median 8, maximum 45), 189 cases above 15 minutes. 3 employees were never late; 4 were late on 10 or
more of the 22 days.

| Department | Late rate | Absence rate |
|---|---:|---:|
| Procurement | 27.3 % | 1.5 % |
| Quality Assurance | 22.7 % | 0.9 % |
| Finance | 21.5 % | 1.4 % |
| Marketing | 20.7 % | 4.0 % |
| Information Technology | 20.5 % | 2.3 % |
| Sales | 20.3 % | 2.3 % |
| Customer Support | 19.8 % | 3.6 % |
| Logistics | 19.7 % | 2.4 % |
| Production | 18.9 % | 2.6 % |
| Human Resources | 18.9 % | 3.0 % |
| Research and Development | 18.2 % | 2.3 % |
| Administration | 17.4 % | 3.8 % |

By weekday the late rate is highest on Monday (23.0 %) and lowest on Tuesday (18.5 %). By schedule the differences are
small (18.8 % to 20.5 %).

Transport mode and commute distance also show differences (public transport 22.6 % vs private car 16.2 %; over 30 km
25.6 % vs under 5 km 15.7 %). **These are not causes**: the data is synthetic and these columns are personal data.
They are shown to HR only as hypotheses to test on real data, and they are stored encrypted.

## 11.5 Consequences for the design

| Finding | Design decision |
|---|---|
| Blank times are expected | NULL in the database, never 0 or an invented time |
| Status hides lateness | Separate `late_minutes`, `early_leave_minutes`, `worked_minutes` and status |
| `attendance_code_demo` is predictable plain text | Stored only as a BCrypt hash; check-in uses accounts + registered PCs |
| `worked_hours` duplicates the times | Kept as `legacy_worked_hours` for reference, recomputed from the times, never used for payroll |
| `department_name`, `scheduled_start/end` repeated in Employees | Normalised: only in departments / work_schedules |
| No grace period in the data | Grace 0 by default, configurable per schedule |
| `record_source` constant, `is_corrected` always "No" | Correction workflow and history designed from the requirements, not from the data |
