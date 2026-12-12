# 12. Data quality and import report

## 12.1 How the import validates a workbook

`ExcelImportService.importWorkbook` (page **Data import**, IT administrator only):

1. **Duplicate file**: SHA-256 of the file compared with completed imports → `409 DUPLICATE_IMPORT` unless "force re-import".
2. **Structure**: required sheets (Departments, WorkSchedules, Employees, Attendance) and columns; otherwise `REJECTED`.
3. **Documentation**: ReadMe and DataDictionary are read; columns not described in the dictionary are reported.
4. **Validation per sheet**, each problem stored as an issue (sheet, row, field, severity, code, message, value):
   - IDs present, well-formed and unique (`INVALID_ID`, `DUPLICATE_KEY`);
   - foreign keys: department and schedule of each employee, employee of each attendance row (`FOREIGN_KEY`, R2/R3/R5);
   - formats: times, dates, numbers, allowed values (`INVALID_FORMAT`, `INVALID_VALUE`);
   - consistency: departure after arrival, status vs times, worked hours vs times (`INCONSISTENT_VALUE`);
   - missing values counted per column and **kept empty** (`MISSING_VALUES`, INFO).
5. **Write** in one transaction: departments, schedules, employees, records (upserts). Rows with errors are skipped and
   reported; employees created in the application and records corrected by HR are never overwritten.
6. Demo attendance codes are stored only as BCrypt hashes. Personal fields are encrypted (AES-256-GCM).
7. Result stored in `import_batches` (counts, status) and `import_issues` (max 5 000 lines), audited (`DATA_IMPORT`).

## 12.2 Result of the import of the course dataset

First start on an empty database, 11 December 2026: **COMPLETED - 12 departments, 4 schedules, 240 employees,
5 214 attendance records (5 214 new). 0 errors, 4 warnings.**

| Severity | Code | Field | Finding |
|---|---|---|---|
| WARNING | UNDOCUMENTED_FIELD | department_name | Column of Employees not described in the DataDictionary |
| WARNING | UNDOCUMENTED_FIELD | hire_date | idem |
| WARNING | UNDOCUMENTED_FIELD | scheduled_end | idem |
| WARNING | UNDOCUMENTED_FIELD | employment_status | idem |
| INFO | README_READ | - | 8 lines of description read (synthetic data notice acknowledged) |
| INFO | DICTIONARY_READ | - | 20 fields documented |
| INFO | INACTIVE_EMPLOYEES | employment_status | 3 inactive employees imported (they cannot sign in or check in) |
| INFO | CODES_HASHED | attendance_code_demo | 240 demo codes stored as BCrypt hashes only |
| INFO | SOURCES | record_source | all 5 214 rows: "Employee code entry" |
| INFO | CORRECTED_IN_FILE | is_corrected | 0 rows marked as corrected |
| INFO | HIDDEN_LATENESS | late_minutes | 19 "Missing departure" rows are also late: kept in late_minutes |
| INFO | MISSING_VALUES | actual_arrival | 133 blanks kept empty |
| INFO | MISSING_VALUES | actual_departure | 219 blanks kept empty |
| INFO | MISSING_VALUES | worked_hours | 86 blanks kept empty |

A forced re-import of the same file gives 0 new, 5 213 unchanged and 1 skipped (a record already corrected by HR
during testing is protected), with no change to the data.

## 12.3 Checks proven by tests

IMP-01 counts, IMP-02 blanks preserved, IMP-03 duplicate refused / forced re-import harmless, IMP-04 an attendance row
for an unknown employee is reported (`FOREIGN_KEY`) and not imported, IMP-05 a workbook without the required sheets is
rejected and a non-Excel file is refused, IMP-06 history and issues visible to IT. See the [test report](testing/test-report.md).

## 12.4 Recommendations for the data owners

1. Add the four undocumented columns to the DataDictionary.
2. Do not use `worked_hours` for payroll: 86 days have no departure and need an HR correction first.
3. Retire `attendance_code_demo`: a predictable code allows clocking in for someone else.
4. Keep transport and commute data only if there is a legal purpose; they are encrypted and visible to the HR manager only.
