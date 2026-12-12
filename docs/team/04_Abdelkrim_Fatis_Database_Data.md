# Abdelkrim Fatis - Database, Excel import, data quality, reports

## Mission
Own the data tier (TP5): the MySQL schema and its rules, the Excel import and its quality report, the reports and
dashboards SQL; lead the installation on the company network and the pilot (T07).

## You own
- `backend/src/main/resources/db/migration/V1__schema.sql`, `V2__reference_data.sql`, `database/create_database.sql`
- `backend/.../importer/*` (ExcelImportService, WorkbookReader, StartupInitializer), `report/*`, `dashboard/*`
- `docs/09-database.md`, `11-dataset-analysis.md`, `12-data-quality-report.md`, `15-installation-guide.md`

## Understand well
- Each table, its keys and cardinalities (ERD), and the rules R1-R8 → constraint names.
- The triggers: audit hash chain (and why the chain head is in its own table), append-only history, no delete,
  `trg_rec_guard_update` with `@correction_allowed`.
- Why unknown times are NULL, why 19 "Missing departure" days are also late, why `worked_hours` is not used for payroll.
- The import steps: SHA-256 duplicate check, structure, validation codes, one transaction, issues table.
- The SQL behind the reports (rates with all records as denominator; repeated lateness with HAVING).
- `log_bin_trust_function_creators` and the backup command.

## Tasks
| Id | Task | Dates |
|---|---|---|
| T03 | Read the schema in MySQL Workbench; run the sample queries of chapter 9; run `DatabaseIT`, `ImportIT`, `ReportIT` | 14-15 Dec |
| T03 | Import a modified workbook (wrong department) and read the issues | 15 Dec |
| T07 | Install on the server, register the pilot PCs with IT, run the pilot, collect problems | 21-24 Dec |

## Demo you present
Import page (result, issues, duplicate refused); a direct SQL `UPDATE` of a time refused by the trigger; audit
"Verify integrity"; monthly report exported to Excel and PDF.

## Definition of done
- [ ] Can draw the ERD from memory and name the constraint for each rule R1-R8
- [ ] Installed the system from zero with the installation guide (and corrected the guide where it was unclear)
- [ ] Backup and restore tried once
- [ ] Pilot report written (what went wrong, what was fixed)
