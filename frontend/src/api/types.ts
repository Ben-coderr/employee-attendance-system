export type Role = 'EMPLOYEE' | 'DEPT_MANAGER' | 'HR_ASSISTANT' | 'HR_MANAGER' | 'MANAGEMENT' | 'IT_ADMIN';

export interface Me {
  userId: number;
  username: string;
  fullName: string;
  role: Role;
  employeeId: string | null;
  departmentId: string | null;
  managedDepartmentId: string | null;
  mustChangePassword: boolean;
}

export interface Page<T> {
  items: T[];
  page: number;
  size: number;
  total: number;
  totalPages?: number;
}

export type RecordStatus = 'PRESENT' | 'LATE' | 'ABSENT' | 'MISSING_CHECKOUT' | 'IN_PROGRESS' | string;

export interface AttendanceRecord {
  recordId: number;
  employeeId: string;
  fullName: string;
  departmentId: string;
  departmentName: string;
  workDate: string;
  scheduleId: string;
  scheduledStart: string | null;
  scheduledEnd: string | null;
  arrivalTime: string | null;
  departureTime: string | null;
  status: RecordStatus;
  lateMinutes: number | null;
  earlyLeaveMinutes: number | null;
  workedMinutes: number | null;
  source: string;
  corrected: boolean;
  legacyStatus: string | null;
  checkinWorkstation: string | null;
  checkoutWorkstation: string | null;
  version: number;
}

export interface CorrectionHistory {
  correctionId: number;
  requestId: number | null;
  oldArrival: string | null;
  oldDeparture: string | null;
  oldStatus: string | null;
  oldLateMinutes: number | null;
  newArrival: string | null;
  newDeparture: string | null;
  newStatus: string | null;
  newLateMinutes: number | null;
  reason: string;
  correctedBy: string;
  correctedAt: string;
}

export interface CorrectionRequest {
  requestId: number;
  employeeId: string;
  employeeName: string;
  departmentId: string;
  departmentName: string;
  recordId: number | null;
  workDate: string;
  currentArrival: string | null;
  currentDeparture: string | null;
  currentStatus: string | null;
  requestedArrival: string | null;
  requestedDeparture: string | null;
  reason: string;
  status: 'PENDING' | 'APPROVED' | 'REJECTED' | 'CANCELLED' | string;
  submittedBy: string;
  submittedAt: string;
  reviewedBy: string | null;
  reviewComment: string | null;
  reviewedAt: string | null;
  version: number;
}

export interface Stats {
  records: number;
  employees: number;
  present: number;
  late: number;
  absent: number;
  missingCheckout: number;
  earlyLeaves: number;
  totalLateMinutes: number;
  avgLateMinutes: number | null;
  maxLateMinutes: number | null;
  workedMinutes: number;
  corrected: number;
  attendanceRate: number | null;
  lateRate: number | null;
  absenceRate: number | null;
  missingCheckoutRate: number | null;
  punctualityRate: number | null;
  workedHours: number;
}
export type PeriodStats = Stats & { period: string };

export interface BrowserStatus {
  registered: boolean;
  workstationId: number | null;
  name: string | null;
  location: string | null;
  assignedEmployeeId: string | null;
  allowedForMe: boolean;
  networkAllowed: boolean;
  workstationRequired: boolean;
  clientIp: string;
  reason: string | null;
}

export interface EmployeeInfo {
  employeeId: string;
  fullName: string;
  departmentId: string;
  departmentName: string;
  jobTitle: string;
  status: string;
  hireDate: string | null;
  scheduleId: string;
  scheduleName: string;
  start: string;
  end: string;
  graceMinutes: number;
}

export interface MyDashboard {
  now: string;
  employee: EmployeeInfo;
  shift: { workDate: string; scheduleId: string; scheduleName: string; start: string; end: string; graceMinutes: number } | null;
  today: AttendanceRecord | null;
  canCheckIn: boolean;
  canCheckOut: boolean;
  hint: string | null;
  workstation: BrowserStatus;
  monthStats: Stats & { trend: PeriodStats[] };
  allTimeStats: Stats & { trend: PeriodStats[] };
  recent: AttendanceRecord[];
  pendingRequests: number | CorrectionRequest[];
}

export interface Kpis {
  totalEmployees: number;
  scheduled: number;
  present: number;
  late: number;
  absent: number;
  missingCheckout: number;
  inProgress: number;
  checkedOut: number;
  earlyLeaves: number;
  awaitingArrival: number;
  notStartedYet: number;
  noRecord: number;
  onLeave?: number;
  attendanceRate: number | null;
  lateRate: number | null;
}

export interface Overview {
  date: string;
  now: string;
  workingDay: boolean;
  departmentId: string | null;
  kpis: Kpis;
  departments: {
    departmentId: string;
    departmentName: string;
    scheduled: number;
    present: number;
    late: number;
    absent: number;
    missingCheckout: number;
    attendanceRate: number | null;
  }[];
  recentActivity: {
    recordId: number;
    employeeId: string;
    employeeName: string;
    departmentName: string;
    type: 'CHECK_IN' | 'CHECK_OUT';
    at: string;
    minutes: number | null;
    source: string;
  }[];
  monthlyTrend: PeriodStats[];
  dailyTrend: PeriodStats[];
  dataRange: { firstDate: string | null; lastDate: string | null; records: number };
  liveSince: string | null;
}

export interface ActivityEvent {
  type: string;
  occurredAt: string;
  employeeId: string;
  employeeName: string;
  departmentId: string;
  departmentName: string;
  recordId: number;
  message: string;
}

export interface AppNotification {
  id: number;
  type: string;
  severity: 'INFO' | 'SUCCESS' | 'WARNING' | 'DANGER';
  title: string;
  message: string;
  link: string | null;
  read: boolean;
  createdAt: string;
}

export interface Employee {
  employeeId: string;
  fullName: string;
  departmentId: string;
  departmentName: string;
  jobTitle: string;
  employmentType: string | null;
  scheduleId: string;
  scheduleName: string;
  scheduleStart: string;
  scheduleEnd: string;
  hireDate: string | null;
  status: string;
  source: string;
  userId: number | null;
  username: string | null;
  role: Role | null;
  accountActive: boolean | null;
  departmentManager: boolean;
  phone: string | null;
  commuteDistance: number | null;
  transportMode: string | null;
  version: number;
}

export interface Department {
  departmentId: string;
  name: string;
  managerEmployeeId: string | null;
  managerName: string | null;
  activeEmployees: number;
  totalEmployees: number;
  records: number;
  attendanceRate: number | null;
  lateRate: number | null;
  absenceRate: number | null;
  missingCheckouts: number;
}

export interface Schedule {
  scheduleId: string;
  name: string;
  startTime: string;
  endTime: string;
  plannedHours: number;
  graceMinutes: number;
  crossesMidnight: boolean;
  active: boolean;
  employees: number;
}

export interface UserRow {
  userId: number;
  username: string;
  email: string | null;
  role: Role;
  roleLabel: string;
  employeeId: string | null;
  employeeName: string | null;
  departmentName: string | null;
  active: boolean;
  locked: boolean;
  mustChangePassword: boolean;
  failedAttempts: number;
  lastLoginAt: string | null;
  createdAt: string;
}

export interface RoleInfo {
  code: Role;
  label: string;
  description: string;
  users: number;
}

export interface Workstation {
  id: number;
  name: string;
  location: string | null;
  assignedEmployeeId: string | null;
  assignedEmployeeName: string | null;
  active: boolean;
  registeredBy: string | null;
  registeredAt: string;
  lastSeenAt: string | null;
  lastIp: string | null;
}

export interface ImportBatch {
  batchId: number;
  fileName: string;
  fileSha256: string;
  status: string;
  forced: boolean;
  departmentsCount: number;
  schedulesCount: number;
  employeesCount: number;
  recordsCount: number;
  recordsSkipped: number;
  errorsCount: number;
  warningsCount: number;
  summary: string | null;
  importedBy: string | null;
  startedAt: string;
  finishedAt: string | null;
}

export interface ImportIssue {
  id?: number;
  sheet: string;
  rowNumber: number | null;
  field: string | null;
  severity: string;
  code: string;
  message: string;
  rawValue: string | null;
}

export interface ImportResult {
  batchId: number;
  status: string;
  fileName: string;
  counts: { departments: number; schedules: number; employees: number; records: number; skipped: number };
  issuesBySeverity: Record<string, number>;
  missingValues: { sheet: string; field: string; blank: number }[];
  sampleIssues: ImportIssue[];
  message: string;
}

export interface AuditRow {
  id: number;
  occurredAt: string;
  actorUserId: number | null;
  actorUsername: string | null;
  action: string;
  entityType: string | null;
  entityId: string | null;
  details: string | null;
  ipAddress: string | null;
}

export interface Setting {
  key: string;
  value: string;
  description: string;
  updatedBy: string | null;
  editable: boolean;
}

export type LeaveType = 'ANNUAL' | 'SICK' | 'TRAINING' | 'UNPAID' | 'OTHER';

export interface LeaveRequest {
  leaveId: number;
  employeeId: string;
  employeeName: string;
  departmentId: string;
  departmentName: string;
  leaveType: LeaveType;
  startDate: string;
  endDate: string;
  workingDays: number;
  reason: string | null;
  status: 'PENDING' | 'APPROVED' | 'REJECTED' | 'CANCELLED' | string;
  submittedBy: string;
  submittedAt: string;
  reviewedBy: string | null;
  reviewComment: string | null;
  reviewedAt: string | null;
  version: number;
}
