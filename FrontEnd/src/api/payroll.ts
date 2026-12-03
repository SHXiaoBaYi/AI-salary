import request from './request';
import type { PageResult } from '@/types/api';
import { getToken } from '@/utils/auth';
import { withBase } from '@/utils/basePath';

export type PayDept = {
  id: number;
  deptName: string;
  sortOrder: number;
  status: number;
};

export type PayPost = {
  id: number;
  postName: string;
  sortOrder: number;
  status: number;
};

export type PayGrade = {
  id: number;
  gradeName: string;
  sortOrder: number;
  status: number;
};

export type PayLateRule = {
  id: number;
  gradeId: number;
  gradeName: string;
  allowCount: number;
  personal1Amount: number;
  personal2Amount: number;
  amtVerbalPraise: number;
  amtCommendation: number;
  amtMerit: number;
  amtMajorMerit: number;
  amtVerbalCritic: number;
  amtBulletinCritic: number;
  amtDemerit: number;
  amtMajorDemerit: number;
};

export type PayEmployee = {
  id: number;
  deptId: number;
  deptName?: string;
  postId: number;
  postName?: string;
  gradeId?: number | null;
  gradeName?: string;
  employeeName: string;
  hireDate: string;
  salaryStandard: number;
  amtPost: number;
  amtFullAttendance: number;
  amtSocialSubsidy: number;
  amtHousingSubsidy: number;
  amtTransport: number;
  amtNoncompete: number;
  amtHygiene: number;
  amtFixedOvertime: number;
  employeeNo?: string;
  phone?: string;
  idCard?: string;
  bankAccount?: string;
  bankName?: string;
  jobStatus: number;
  workPlace?: string;
  hukouType?: string;
  socialBase?: number | null;
  socialAccount?: string;
};

export function getPayDeptsApi() {
  return request.get<unknown, PayDept[]>('/payroll/base/depts');
}

export function pagePayDeptsApi(params: { deptName?: string; status?: number; pageNum?: number; pageSize?: number }) {
  return request.post<unknown, PageResult<PayDept>>('/payroll/base/depts/list', params);
}

export function savePayDeptApi(data: Partial<PayDept>) {
  return request.post('/payroll/base/depts', data);
}

export function deletePayDeptApi(id: number) {
  return request.delete(`/payroll/base/depts/${id}`);
}

export function getPayPostsApi() {
  return request.get<unknown, PayPost[]>('/payroll/base/posts');
}

export function pagePayPostsApi(params: { postName?: string; status?: number; pageNum?: number; pageSize?: number }) {
  return request.post<unknown, PageResult<PayPost>>('/payroll/base/posts/list', params);
}

export function savePayPostApi(data: Partial<PayPost>) {
  return request.post('/payroll/base/posts', data);
}

export function deletePayPostApi(id: number) {
  return request.delete(`/payroll/base/posts/${id}`);
}

export function getPayGradesApi() {
  return request.get<unknown, PayGrade[]>('/payroll/base/grades');
}

export function pagePayGradesApi(params: { gradeName?: string; status?: number; pageNum?: number; pageSize?: number }) {
  return request.post<unknown, PageResult<PayGrade>>('/payroll/base/grades/list', params);
}

export function savePayGradeApi(data: Partial<PayGrade>) {
  return request.post('/payroll/base/grades', data);
}

export function deletePayGradeApi(id: number) {
  return request.delete(`/payroll/base/grades/${id}`);
}

export function getPayLateRulesApi() {
  return request.get<unknown, PayLateRule[]>('/payroll/base/late-rules');
}

export function savePayLateRuleApi(
  data: Pick<
    PayLateRule,
    | 'id'
    | 'allowCount'
    | 'personal1Amount'
    | 'personal2Amount'
    | 'amtVerbalPraise'
    | 'amtCommendation'
    | 'amtMerit'
    | 'amtMajorMerit'
    | 'amtVerbalCritic'
    | 'amtBulletinCritic'
    | 'amtDemerit'
    | 'amtMajorDemerit'
  >,
) {
  return request.put('/payroll/base/late-rules', data);
}

export function getPayEmployeeListApi(data: Record<string, unknown>) {
  return request.post<unknown, PageResult<PayEmployee>>('/payroll/employee/list', data);
}

export function savePayEmployeeApi(data: Partial<PayEmployee>) {
  return request.post('/payroll/employee', data);
}

export function deletePayEmployeeApi(id: number) {
  return request.delete(`/payroll/employee/${id}`);
}

export type PayDingTalkSyncResult = {
  deptCount: number;
  employeeCount: number;
  created: number;
  updated: number;
  resigned: number;
};

export function syncPayEmployeeFromDingTalkApi() {
  return request.post<unknown, PayDingTalkSyncResult>('/payroll/employee/sync-dingtalk', {}, { timeout: 120000 });
}

export type PayWageExportJob = {
  jobId: string;
  period: string;
  status: 'pending' | 'running' | 'done' | 'failed' | string;
  percent: number;
  message?: string;
  fileName?: string;
};

export type PayWageExportStart = {
  period: string;
  employeeName?: string;
  deptId?: number;
  postId?: number;
  gradeId?: number;
  jobStatus?: number;
  workPlace?: string;
};

export function startPayWageExportApi(data: PayWageExportStart) {
  return request.post<unknown, PayWageExportJob>('/payroll/employee/wage-export/start', data, { timeout: 60000 });
}

export function getPayWageExportProgressApi(jobId: string) {
  return request.get<unknown, PayWageExportJob>(`/payroll/employee/wage-export/${jobId}/progress`);
}

export async function downloadPayWageExportApi(jobId: string, fileName?: string) {
  const token = getToken();
  const res = await fetch(withBase(`/api/payroll/employee/wage-export/${jobId}/download`), {
    headers: { Authorization: `Bearer ${token}` },
  });
  if (!res.ok) {
    throw new Error('下载失败');
  }
  const blob = await res.blob();
  const objectUrl = window.URL.createObjectURL(blob);
  const a = document.createElement('a');
  a.style.display = 'none';
  a.href = objectUrl;
  a.download = fileName || '员工工资明细.xlsx';
  document.body.appendChild(a);
  a.click();
  document.body.removeChild(a);
  window.URL.revokeObjectURL(objectUrl);
}

export type PaySocialRuleItem = {
  id: number;
  itemCode: string;
  itemName: string;
  employerRate: number;
  personalRate: number;
  baseMin?: number | null;
  baseMax?: number | null;
  sortOrder: number;
};

export type PaySocialRule = {
  id: number;
  ruleCode: string;
  regionName: string;
  hukouType: string;
  baseMin: number;
  baseMax: number;
  remark: string;
  sortOrder: number;
  items: PaySocialRuleItem[];
};

export function getPaySocialRulesApi() {
  return request.get<unknown, PaySocialRule[]>('/payroll/social/rules');
}

export type PayFeeCategory = {
  id: number;
  categoryName: string;
  monthRule?: string;
  /** add=加钱类 deduct=扣费类 */
  feeKind: 'add' | 'deduct';
  sortOrder: number;
};

export type PayEmployeeFee = {
  id: number;
  employeeId: number;
  employeeName: string;
  deptName?: string;
  categoryId: number;
  categoryName: string;
  feeKind?: 'add' | 'deduct';
  feeMonth: string;
  amount: number;
  imageUrl: string;
  remark: string;
};

export function getPayFeeCategoriesApi() {
  return request.get<unknown, PayFeeCategory[]>('/payroll/fee/categories');
}

export function savePayFeeCategoryApi(data: { id?: number; categoryName: string; feeKind: 'add' | 'deduct' }) {
  return request.post('/payroll/fee/categories', data);
}

export function deletePayFeeCategoryApi(id: number) {
  return request.delete(`/payroll/fee/categories/${id}`);
}

export function pagePayEmployeeFeesApi(params: {
  employeeName?: string;
  deptId?: number;
  categoryId?: number;
  feeMonth?: string;
  pageNum?: number;
  pageSize?: number;
}) {
  return request.post<unknown, PageResult<PayEmployeeFee>>('/payroll/fee/list', params);
}

export function savePayEmployeeFeeApi(data: {
  id?: number;
  employeeId: number;
  categoryId: number;
  feeMonth: string;
  amount: number;
  imageUrl: string;
  remark?: string;
}) {
  return request.post('/payroll/fee', data);
}

export function deletePayEmployeeFeeApi(id: number) {
  return request.delete(`/payroll/fee/${id}`);
}

export function uploadPayFeeImageApi(file: File) {
  const body = new FormData();
  body.append('file', file);
  return request.post<unknown, { url: string }>('/payroll/fee/image', body);
}

export type PayAttendance = {
  id: number;
  period: string;
  employeeName: string;
  deptName?: string;
  workDate: string;
  checkType: string;
  timeResult: string;
  userCheckTime?: string;
  baseCheckTime?: string;
};

export type PayAttendanceSummary = {
  id: number;
  period: string;
  employeeId: number;
  employeeName: string;
  deptName?: string;
  lateEarlyCount: number;
  personal1Count: number;
  personal2Count: number;
  absentCount: number;
  missingCardCount: number;
  annualLeaveDays: number;
  specialLeaveDays: number;
  actualRestDays: number;
  remainingCompDays: number;
};

export type PayBulletin = {
  id: number;
  period: string;
  title: string;
  categoryName?: string;
  author?: string;
  bulletinKind: string;
  plainContent?: string;
  publishTime?: string;
  receiverText?: string;
};

export type PayDingTalkPull = {
  period: string;
  recordCount: number;
  message: string;
};

export type PayMonthPullStatus = {
  period: string;
  attendance?: { recordCount?: number; syncedAt?: string };
  bulletin?: { recordCount?: number; syncedAt?: string };
};

export function pagePayAttendanceApi(params: {
  period?: string;
  employeeName?: string;
  deptName?: string;
  timeResult?: string;
  pageNum?: number;
  pageSize?: number;
}) {
  return request.post<unknown, PageResult<PayAttendance>>('/payroll/attendance/list', params);
}

export function pagePayAttendanceSummaryApi(params: {
  period?: string;
  employeeName?: string;
  deptName?: string;
  pageNum?: number;
  pageSize?: number;
}) {
  return request.post<unknown, PageResult<PayAttendanceSummary>>('/payroll/attendance/summary/list', params);
}

export function rebuildPayAttendanceSummaryApi(period: string) {
  return request.post<unknown, number>('/payroll/attendance/summary/rebuild', { period }, { timeout: 300000 });
}

export function syncPayAttendanceApi(period: string) {
  return request.post<unknown, PayDingTalkPull>('/payroll/attendance/sync', { period }, { timeout: 300000 });
}

export function pagePayBulletinsApi(params: {
  period?: string;
  title?: string;
  bulletinKind?: string;
  pageNum?: number;
  pageSize?: number;
}) {
  return request.post<unknown, PageResult<PayBulletin>>('/payroll/bulletin/list', params);
}

export function syncPayBulletinApi(period: string) {
  return request.post<unknown, PayDingTalkPull>('/payroll/bulletin/sync', { period }, { timeout: 180000 });
}

export function getPayPullStatusApi(period: string) {
  return request.get<unknown, PayMonthPullStatus>('/payroll/dingtalk/pull-status', { params: { period } });
}

export type PayPerformance = {
  id: number;
  employeeId: number;
  employeeName?: string;
  deptName?: string;
  postName?: string;
  gradeName?: string;
  period: string;
  coefficient: number;
  remark?: string;
};

export function pagePayPerformancesApi(params: {
  period?: string;
  employeeName?: string;
  deptId?: number;
  pageNum?: number;
  pageSize?: number;
}) {
  return request.post<unknown, PageResult<PayPerformance>>('/payroll/performance/list', params);
}

export function savePayPerformanceApi(data: Partial<PayPerformance>) {
  return request.post('/payroll/performance', data);
}

export function deletePayPerformanceApi(id: number) {
  return request.delete(`/payroll/performance/${id}`);
}

export function generatePayPerformanceApi(period: string) {
  return request.post<unknown, number>('/payroll/performance/generate', { period });
}

export type PayReward = {
  id: number;
  period: string;
  employeeId: number;
  employeeName?: string;
  deptName?: string;
  gradeName?: string;
  bulletinId?: number | null;
  bulletinTitle?: string;
  rewardKind: string;
  reason?: string;
  times: number;
  unitAmount?: number | null;
  amount: number;
  amountSource?: string;
  remark?: string;
};

export function pagePayRewardsApi(params: {
  period?: string;
  employeeName?: string;
  deptId?: number;
  rewardKind?: string;
  pageNum?: number;
  pageSize?: number;
}) {
  return request.post<unknown, PageResult<PayReward>>('/payroll/reward/list', params);
}

export function savePayRewardApi(data: {
  id?: number;
  period: string;
  employeeId: number;
  rewardKind: string;
  reason?: string;
  times: number;
  amount: number;
  remark?: string;
}) {
  return request.post('/payroll/reward', data);
}

export function deletePayRewardApi(id: number) {
  return request.delete(`/payroll/reward/${id}`);
}

export type PayWorkCalendar = {
  year: number;
  month: number;
  calendarDays: number;
  holidayName: string;
  holidayDays: number;
  dualRest: number;
  dualWork: number;
  dualPay: number;
  singleRest: number;
  singleWork: number;
  singlePay: number;
  altRest: number;
  altWork: number;
  altPay: number;
};

export function getPayCalendarApi(year: number) {
  return request.get<unknown, PayWorkCalendar[]>('/payroll/calendar', { params: { year } });
}

export function savePayCalendarApi(year: number, months: PayWorkCalendar[]) {
  return request.put('/payroll/calendar', {
    year,
    months: months.map((row) => ({
      month: row.month,
      holidayName: row.holidayName,
      holidayDays: row.holidayDays,
      dualRest: row.dualRest,
      dualWork: row.dualWork,
      dualPay: row.dualPay,
      singleRest: row.singleRest,
      singleWork: row.singleWork,
      singlePay: row.singlePay,
      altRest: row.altRest,
      altWork: row.altWork,
      altPay: row.altPay,
    })),
  });
}

export type AncProductRate = {
  id: number;
  sortNo: number;
  productName: string;
  category: string;
  categoryLabel: string;
  amount: number;
  unit: string;
  unitLabel: string;
  gramWeight?: number | null;
  accrue: number;
  status: number;
  remark?: string;
};

export type AncTier = {
  id?: number;
  tierType?: string;
  lowerExclusive: number;
  upperInclusive?: number | null;
  rate: number;
  sortNo?: number;
};

export type AncChannelRule = {
  id: number;
  channelCode: string;
  channelName: string;
  weekStart: number;
  weekLabel: string;
  effectiveFrom?: string | null;
  effectiveTo?: string | null;
  remark?: string;
  status: number;
  sortOrder: number;
  gmvTiers: AncTier[];
  fanTiers: AncTier[];
};

export type AncPolicyStep = {
  seq: number;
  title: string;
  origin: string;
  detail: string;
};

export type AncPolicyExample = {
  channel: string;
  scene: string;
  result: string;
};

export type AncPolicy = {
  steps: AncPolicyStep[];
  examples: AncPolicyExample[];
};

export type AncPreview = {
  matchedProduct: string;
  categoryLabel: string;
  unitLabel: string;
  gramsPerUnit?: number | null;
  totalGrams?: number | null;
  productCommission: number;
  lineNetGmv?: number | null;
  weekNetGmv?: number | null;
  extraCommission: number;
  fanCommission: number;
  total: number;
  notes: string[];
};

export type AncProductMap = {
  id: number;
  sortNo: number;
  ruleKind: string;
  ruleKindLabel: string;
  keyword: string;
  unlessKeyword?: string;
  standardName: string;
  category: string;
  categoryLabel: string;
  gramMode: string;
  gramModeLabel: string;
  status: number;
  remark?: string;
};

export function pageAncMapsApi(params: {
  keyword?: string;
  category?: string;
  status?: number;
  pageNum?: number;
  pageSize?: number;
}) {
  return request.post<unknown, PageResult<AncProductMap>>('/payroll/anchor/maps/list', params);
}

export function saveAncMapApi(data: Partial<AncProductMap> & { ruleKind: string; gramMode: string }) {
  return request.post('/payroll/anchor/maps', data);
}

export function deleteAncMapApi(id: number) {
  return request.delete(`/payroll/anchor/maps/${id}`);
}

export function pageAncProductsApi(params: {
  productName?: string;
  category?: string;
  status?: number;
  pageNum?: number;
  pageSize?: number;
}) {
  return request.post<unknown, PageResult<AncProductRate>>('/payroll/anchor/products/list', params);
}

export function saveAncProductApi(data: Partial<AncProductRate>) {
  return request.post('/payroll/anchor/products', data);
}

export function deleteAncProductApi(id: number) {
  return request.delete(`/payroll/anchor/products/${id}`);
}

export function syncAncProductsApi() {
  return request.post<unknown, number>('/payroll/anchor/products/sync');
}

export async function downloadAncTemplateApi(type: string, fileName: string) {
  const token = getToken();
  const res = await fetch(withBase(`/api/payroll/anchor/import/template?type=${encodeURIComponent(type)}`), {
    headers: { Authorization: `Bearer ${token}` },
  });
  if (!res.ok) {
    throw new Error('下载失败');
  }
  const blob = await res.blob();
  const objectUrl = window.URL.createObjectURL(blob);
  const a = document.createElement('a');
  a.style.display = 'none';
  a.href = objectUrl;
  a.download = fileName;
  document.body.appendChild(a);
  a.click();
  document.body.removeChild(a);
  window.URL.revokeObjectURL(objectUrl);
}

export function importAncExcelApi(type: string, file: File, channelCode?: string) {
  const body = new FormData();
  body.append('type', type);
  body.append('file', file);
  if (channelCode) body.append('channelCode', channelCode);
  return request.post<unknown, AncImportResult>('/payroll/anchor/import', body, { timeout: 120000 });
}

export function getAncChannelsApi() {
  return request.get<unknown, AncChannelRule[]>('/payroll/anchor/channels');
}

export function saveAncChannelApi(data: {
  id: number;
  channelName: string;
  weekStart: number;
  effectiveFrom?: string | null;
  effectiveTo?: string | null;
  remark?: string;
  status: number;
  gmvTiers: Pick<AncTier, 'lowerExclusive' | 'upperInclusive' | 'rate'>[];
  fanTiers: Pick<AncTier, 'lowerExclusive' | 'upperInclusive' | 'rate'>[];
}) {
  return request.put('/payroll/anchor/channels', data);
}

export function getAncPolicyApi() {
  return request.get<unknown, AncPolicy>('/payroll/anchor/policy');
}

export type AncAnchor = {
  id: number;
  anchorName: string;
  douyinId?: string;
  douyinNickname?: string;
  channelCode?: string;
  channelLabel?: string;
  shopName?: string;
  phone?: string;
  status: number;
  remark?: string;
};

export type AncImportResult = {
  inserted: number;
  updated: number;
  failed: number;
  products: number;
  notes?: string[];
  errors?: string[];
};

export type AncSaleLine = {
  id: number;
  parentOrderNo: string;
  subOrderNo: string;
  payTime?: string | null;
  productName: string;
  spec?: string;
  standardName?: string;
  category?: string;
  categoryLabel?: string;
  accrueUnit?: string;
  accrueUnitLabel?: string;
  accrueBasis?: number | null;
  qty: number;
  unitPrice?: number;
  payable?: number;
  freight?: number;
  refundAmount?: number;
  netAmount?: number;
  orderStatus?: string;
  talentId?: string;
  talentName?: string;
  afterSaleStatus?: string;
  trafficType?: string;
  anchorId?: number;
  anchorName?: string;
  channelCode?: string;
  channelLabel?: string;
  shopName?: string;
  remark?: string;
  commissionLocked?: boolean;
};

export function pageAncAnchorsApi(params: {
  anchorName?: string;
  douyinId?: string;
  channelCode?: string;
  status?: number;
  pageNum?: number;
  pageSize?: number;
}) {
  return request.post<unknown, PageResult<AncAnchor>>('/payroll/anchor/hosts/list', params);
}

export function getAncAnchorOptionsApi() {
  return request.get<unknown, AncAnchor[]>('/payroll/anchor/hosts/options');
}

export function saveAncAnchorApi(data: Partial<AncAnchor>) {
  return request.post('/payroll/anchor/hosts', data);
}

export function deleteAncAnchorApi(id: number) {
  return request.delete(`/payroll/anchor/hosts/${id}`);
}

export async function exportAncSalesApi(params: Record<string, unknown>) {
  const token = getToken();
  const res = await fetch(withBase('/api/payroll/anchor/sales/export'), {
    method: 'POST',
    headers: {
      Authorization: `Bearer ${token}`,
      'Content-Type': 'application/json',
    },
    body: JSON.stringify(params ?? {}),
  });
  if (!res.ok) {
    throw new Error('导出失败');
  }
  const blob = await res.blob();
  const objectUrl = window.URL.createObjectURL(blob);
  const a = document.createElement('a');
  a.style.display = 'none';
  a.href = objectUrl;
  a.download = '销售明细.xlsx';
  document.body.appendChild(a);
  a.click();
  document.body.removeChild(a);
  window.URL.revokeObjectURL(objectUrl);
}

export function pageAncSalesApi(params: {
  subOrderNo?: string;
  productName?: string;
  talentId?: string;
  anchorId?: number;
  trafficType?: string;
  payTimeStart?: string;
  payTimeEnd?: string;
  pageNum?: number;
  pageSize?: number;
}) {
  return request.post<unknown, PageResult<AncSaleLine>>('/payroll/anchor/sales/list', params);
}

export function saveAncSaleApi(data: Partial<AncSaleLine>) {
  return request.post('/payroll/anchor/sales', data);
}

export function deleteAncSaleApi(id: number) {
  return request.delete(`/payroll/anchor/sales/${id}`);
}

export function previewAncCommissionApi(data: {
  channelCode?: string;
  productName?: string;
  spec?: string;
  qty?: number;
  payable?: number;
  freight?: number;
  refundAmount?: number;
  refundAgreed?: boolean;
  weekNetGmv?: number;
  fanCount?: number;
}) {
  return request.post<unknown, AncPreview>('/payroll/anchor/preview', data);
}

export type AncRefund = {
  id: number;
  afterSaleNo?: string;
  orderNo?: string;
  subOrderNo: string;
  productName?: string;
  productId?: string;
  payableAmount?: number;
  freightAmount?: number;
  payDiscount?: string;
  taxAmount?: number;
  shipStatus?: string;
  afterSaleType?: string;
  refundGoodsAmount: number;
  refundFreightAmount?: number;
  refundPayDiscount?: string;
  refundTaxAmount?: number;
  afterSaleStatus: string;
  agreed?: boolean;
  applyTime?: string | null;
  refundMethod?: string;
  voucherUploaded?: string;
  afterSaleReason?: string;
  reasonTag?: string;
  returnLogisticsNo?: string;
  returnException?: string;
  returnShipTime?: string | null;
  returnLogisticsCompany?: string;
  autoDeadline?: string | null;
  agreeTime?: string | null;
  merchantRefundTime?: string | null;
  arrivalTime?: string | null;
  closeTime?: string | null;
  returnAddress?: string;
  returnContact?: string;
  returnPhone?: string;
  arbitrationStatus?: string;
  disputeParty?: string;
  fastRefund?: string;
  rejectSignRefund?: string;
  shipLogisticsNo?: string;
  shipLogisticsStatus?: string;
  exchangeLogisticsNo?: string;
  returnLogisticsStatus?: string;
  finishTime?: string | null;
  orderRemark?: string;
  buyerRemark?: string;
  merchantCode?: string;
  shopName?: string;
  rowTag?: string;
  refundTime?: string | null;
  remark?: string;
  operatorName?: string;
  negotiateLog?: string;
  exchangeProduct?: string;
  commissionLocked?: boolean;
};

export type AncSchedule = {
  id: number;
  anchorId: number;
  anchorName?: string;
  channelCode: string;
  channelLabel?: string;
  liveStart: string;
  liveEnd: string;
  summaryFanCount?: number | null;
  confirmedFanCount?: number | null;
  rawFanCount?: number;
  fanMismatch?: boolean;
  remark?: string;
  commissionLocked?: boolean;
};

export type AncFan = {
  id: number;
  douyinNo: string;
  nickname?: string;
  liveStart: string;
  fanCount?: number;
  fromLive?: boolean;
  excluded?: boolean;
  remark?: string;
  commissionLocked?: boolean;
};

export type AncWeekBill = {
  anchorId: number;
  anchorName?: string;
  orderCount: number;
  productCommission: number;
  weekNetGmv: number;
  extraCommission: number;
  fanRawCount: number;
  fanSummaryCount?: number | null;
  fanCount: number;
  fanMismatch?: boolean;
  fanCommission: number;
  totalAmount: number;
  remark?: string;
  calculatedAt?: string;
};

export type AncWeekUnmatched = {
  subOrderNo: string;
  payTime?: string;
  productName?: string;
  payable?: number;
  talentId?: string;
  reason?: string;
};

export type AncWeekChannel = {
  channelCode: string;
  channelName: string;
  weekStart: string;
  weekEnd: string;
  weekLabel: string;
  payStatus?: number;
  paidBy?: string;
  paidAt?: string;
  bills: AncWeekBill[];
};

export type AncWeekLine = {
  channelCode?: string;
  channelLabel?: string;
  anchorId?: number;
  anchorName?: string;
  subOrderNo: string;
  payTime?: string;
  productName?: string;
  spec?: string;
  standardName?: string;
  categoryLabel?: string;
  qty?: number;
  netAmount?: number;
  productCommission?: number;
};

export type AncWeekResult = {
  weekDate: string;
  unmatchedCount?: number;
  unmatched?: AncWeekUnmatched[];
  channels: AncWeekChannel[];
};

export function pageAncRefundsApi(params: {
  afterSaleNo?: string;
  orderNo?: string;
  subOrderNo?: string;
  afterSaleStatus?: string;
  productName?: string;
  pageNum?: number;
  pageSize?: number;
}) {
  return request.post<unknown, PageResult<AncRefund>>('/payroll/anchor/refunds/list', params);
}

export function saveAncRefundApi(data: Partial<AncRefund>) {
  return request.post('/payroll/anchor/refunds', data);
}

export function deleteAncRefundApi(id: number) {
  return request.delete(`/payroll/anchor/refunds/${id}`);
}

export function pageAncSchedulesApi(params: {
  anchorId?: number;
  channelCode?: string;
  liveStartFrom?: string;
  liveStartTo?: string;
  pageNum?: number;
  pageSize?: number;
}) {
  return request.post<unknown, PageResult<AncSchedule>>('/payroll/anchor/schedules/list', params);
}

export function saveAncScheduleApi(data: Partial<AncSchedule>) {
  return request.post('/payroll/anchor/schedules', data);
}

export function deleteAncScheduleApi(id: number) {
  return request.delete(`/payroll/anchor/schedules/${id}`);
}

export function pageAncFansApi(params: {
  douyinNo?: string;
  liveStartFrom?: string;
  liveStartTo?: string;
  pageNum?: number;
  pageSize?: number;
}) {
  return request.post<unknown, PageResult<AncFan>>('/payroll/anchor/fans/list', params);
}

export function saveAncFanApi(data: Partial<AncFan>) {
  return request.post('/payroll/anchor/fans', data);
}

export function deleteAncFanApi(id: number) {
  return request.delete(`/payroll/anchor/fans/${id}`);
}

export type AncLiveSession = {
  id: number;
  accountName?: string;
  douyinNo?: string;
  liveStart?: string;
  liveEnd?: string;
  durationMinutes?: number | null;
  exposureUsers?: number | null;
  watchUsers?: number | null;
  peakOnline?: number | null;
  avgOnline?: number | null;
  avgWatchMinutes?: number | null;
  commentCount?: number | null;
  newGroupCount?: number | null;
  newFanCount?: number;
  scheduleId?: number;
  anchorId?: number;
  anchorName?: string;
  channelCode?: string;
  channelLabel?: string;
  scheduleStart?: string | null;
  scheduleEnd?: string | null;
  linked?: boolean;
  commissionLocked?: boolean;
};

export function pageAncLivesApi(params: {
  accountName?: string;
  anchorName?: string;
  liveStartFrom?: string;
  liveStartTo?: string;
  pageNum?: number;
  pageSize?: number;
}) {
  return request.post<unknown, PageResult<AncLiveSession>>('/payroll/anchor/lives/list', params);
}

export function deleteAncLiveApi(id: number) {
  return request.delete(`/payroll/anchor/lives/${id}`);
}

export function listAncWeeksApi(data: { weekDate?: string; channelCode?: string }) {
  return request.post<unknown, AncWeekResult>('/payroll/anchor/weeks/list', data);
}

export function settleAncWeekApi(data: { weekDate?: string; channelCode?: string }) {
  return request.post<unknown, AncWeekResult>('/payroll/anchor/weeks/settle', data);
}

export function payAncWeekApi(data: { weekDate?: string; channelCode?: string }) {
  return request.post<unknown, AncWeekResult>('/payroll/anchor/weeks/pay', data);
}

export function pageAncWeekLinesApi(data: {
  weekDate?: string;
  channelCode?: string;
  anchorId?: number;
  pageNum?: number;
  pageSize?: number;
}) {
  return request.post<unknown, PageResult<AncWeekLine>>('/payroll/anchor/weeks/lines', data);
}

export function savePaySocialRuleApi(data: Pick<PaySocialRule, 'id' | 'baseMin' | 'baseMax' | 'remark' | 'items'>) {
  return request.put('/payroll/social/rules', {
    id: data.id,
    baseMin: data.baseMin,
    baseMax: data.baseMax,
    remark: data.remark,
    items: data.items.map((item) => ({
      id: item.id,
      employerRate: item.employerRate,
      personalRate: item.personalRate,
      baseMin: item.baseMin ?? null,
      baseMax: item.baseMax ?? null,
    })),
  });
}
