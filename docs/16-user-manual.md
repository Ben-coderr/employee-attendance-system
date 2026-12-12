# 16. User manual

Open the address given by the IT department (for example `http://pointage.company.local:8080`) in Chrome, Edge or
Firefox. The menu on the left shows only the pages your role may use.

## 16.1 Signing in

![Login](screenshots/01-login.png)

1. Enter your username (or e-mail) and password. The eye icon shows the password while you type.
2. Tick **Remember me** only on your own office computer (14 days).
3. After 5 wrong passwords the account is locked for 15 minutes; the IT administrator can unlock it.
4. If the password was reset, the application asks for a new one first (10+ characters, letters and digits).

![Forced password change](screenshots/36-forced-change-password.png)

**Navigation.** The menu on the left shows only the pages your role may open. On a computer, the small round button on the
right edge of the menu (or **Ctrl + B**, **⌘ + B** on a Mac) shrinks the menu to icons and gives more room to tables and
charts; hover an icon to see its name. The choice is remembered on that computer. On a phone, the menu opens with the
☰ button.

## 16.2 Employee

### Check in and check out - page *My day* (`/me`)

![Employee dashboard](screenshots/02-employee-dashboard.png)

On a phone the menu opens with the button at the top left:

![Mobile dashboard](screenshots/47-mobile-employee-dashboard.png)

- The card shows today's shift (for example 08:30-16:30) and your state.
- Click **Check in** when you arrive and **Check out** when you leave. The **server time** is used, not your computer's.
- Check-in opens 2 hours before your shift and closes at its end. Weekends are not working days.
- It works only from a **registered company computer** on the company network. If it is refused, the banner explains
  why (computer not registered, assigned to someone else, deactivated, or outside the network): use your office PC
  or the shared reception PC.
- If you are late, the message says by how many minutes. If you forget to check out, the day becomes
  *Missing check-out* two hours after the end of your shift: send a correction request.

### My attendance (`/my/attendance`)

![My attendance](screenshots/03-my-attendance.png)

Your days with arrival, departure, status, late and early minutes. Filter by period or status. Use **Request a
correction** on a wrong day.

### My requests (`/my/requests`)

![My requests](screenshots/04-my-requests.png)
![Correction request form](screenshots/05-correction-request-form.png)

**New request**: choose the day, the correct arrival and/or departure, and explain (at least 10 characters). Requests
are accepted for the last 60 days, one pending request per day. You can cancel a pending request. You are notified when
HR approves or rejects it.

### My leave (`/my/leave`)

![My leave](screenshots/49-employee-my-leave.png)
![Leave request form](screenshots/50-employee-leave-form.png)

**Request leave**: choose the type (annual, sick, training, unpaid, other), pick the first and the last day in the
calendar and, if you want, a reason (required for unpaid and other). Leave is requested in advance: for a day that is
already over, use a correction request. You see how many working days the leave covers; you can cancel a pending
request or an approved leave that has not started. On approved leave days you are not counted absent.

### Using the application from a phone

The pages adapt to a phone screen. On the company Wi-Fi, open the server address in the phone's browser and choose
**Add to Home Screen** (Safari) or **Install app** (Chrome): the application then opens from its own icon, without the
browser bars. Chrome on Android shows the install option only once the server uses HTTPS (deployment step). The phone
is useful for following attendance, requests, leave and notifications; check-in itself is still accepted only from
registered company computers.

## 16.3 Department manager, HR and management

### Dashboard (`/dashboard`)

![Dashboard](screenshots/10-hr-dashboard-2026-10-14.png)

Choose a date (the course dataset covers 5 Oct - 3 Nov 2026). Cards: employees, present, late, absent, missing
check-outs, attendance rate, still expected. Below: departments, monthly and daily trends, and the live activity
(updated automatically). A department manager sees only their department.

![Department manager dashboard](screenshots/38-dept-manager-dashboard.png)
![Management dashboard](screenshots/37-management-dashboard.png)

### Attendance (`/attendance`)

![Attendance](screenshots/11-attendance-filter-late.png)

Filter by period, department, employee and status (present, late, on time, absent, missing check-out, in progress,
early leave, corrected). Click a row for the details and the correction history. HR users get a **Correct** form:
enter both times as they should be (an empty field means "no time") and a reason; the old values stay in the history.

![Record drawer](screenshots/12-attendance-record-drawer.png)
![Corrected record and its history](screenshots/19-corrected-record-history.png)

### Corrections (`/corrections`)

![Corrections](screenshots/18-correction-review.png)

HR reviews pending requests: compare current and requested times, then **Approve** (optionally adjusting the times)
or **Reject** with a comment. You cannot process your own request. If a colleague processed it first, the page says so.

### Leave (`/leave`)

![Leave requests](screenshots/51-hr-leave-requests.png)
![Leave review](screenshots/52-hr-leave-review.png)

HR assistants and the HR manager review pending leave: **Approve**, or **Reject** with a comment. The employee is
notified, and so is their department manager when the leave is approved. Department managers see the leave of their own
department and management sees all leave (read only). **Away today only** lists who is on leave today. On the
dashboard, people on approved leave are shown as "on leave" and are not counted absent.

### Employees, departments, schedules (`/employees`, `/departments`, `/schedules`)

![Employees](screenshots/13-employees.png)

The HR manager adds and edits employees (personal fields are visible to the HR manager only), deactivates them
(their account is disabled), creates departments and chooses the manager, creates schedules (grace minutes, overnight
shifts) and assigns employees to them.

![Departments](screenshots/15-departments.png)
![Schedules](screenshots/16-schedules.png)

### Reports (`/reports`)

![Reports](screenshots/20-reports.png)

Choose a period and a department: rates, comparison of departments, daily trend, weekdays, repeated lateness,
statistics per employee. **Export** the monthly, daily or lateness report to **Excel** or **PDF**.

## 16.4 Notifications (`/notifications`)

![Notifications](screenshots/23-hr-notifications.png)

The bell shows unread messages in real time (late arrivals in your team, requests to review, decisions on your
requests...). Click a message to open the related page; mark one or all as read.

![Notification bell](screenshots/46-employee-notification-bell.png)

## 16.5 IT administrator

| Page | What to do |
|---|---|
| Users (`/users`) | Create accounts (the temporary password is shown **once**), change role, activate/deactivate, unlock, reset password |
| Workstations (`/workstations`) | **Register this computer** on each office PC (sign in as admin on that PC), assign it to an employee or leave it shared, deactivate a lost/replaced PC |
| Data import (`/import`) | Upload the Excel workbook; read the result and the issues; the same file is refused unless "force re-import" is ticked |
| Audit log (`/audit`) | Search by date, action, user; **Verify integrity** checks the hash chain |
| Settings (`/settings`) | Company networks, check-in window, closing delay, repeated-lateness threshold, working days |

![Users](screenshots/28-it-users.png)
![Temporary password shown once](screenshots/29-it-user-created-temp-password.png)
![Workstations](screenshots/30-it-workstations.png)
![Import](screenshots/31-it-import-history.png)
![Import issues](screenshots/32-it-import-issues.png)
![Audit](screenshots/25-audit-verify.png)
![Settings](screenshots/35-it-settings-edit.png)

## 16.6 Access refused and unknown pages

A page that your role may not open shows "403 - access denied"; an unknown address shows "404".

![403](screenshots/06-forbidden-403.png)

## 16.7 Accounts of the classroom demo (never in production)

With `APP_DEMO_ACCOUNTS=true` every active employee has an account: **username = employee ID in lower case**
(`e0001` ... `e0240`), password = `DEMO_INITIAL_PASSWORD` chosen at installation. The role comes from the job title:

| Job title | Role |
|---|---|
| HR Manager | HR manager |
| HR Assistant, HR Officer | HR assistant |
| System Administrator | IT administrator |
| One per department (D02-D12), chosen by title (manager, supervisor, team leader) or seniority | Department manager |
| All others | Employee |

Department managers created: D02 = E0192, D03 = E0089, D04 = E0098, D05 = E0115, D06 = E0102, D07 = E0090,
D08 = E0163, D09 = E0229, D10 = E0198, D11 = E0008, D12 = E0099 (D01 Human Resources is covered by the HR roles).
Extra accounts: `management` (company management) and `admin` (IT administrator, password `APP_ADMIN_PASSWORD`).
HR can change any manager in *Departments*.
