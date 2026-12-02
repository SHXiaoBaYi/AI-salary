import { memo, useEffect, useLayoutEffect, useState } from 'react';
import { Alert, App, Button, Card, DatePicker, Select, Table, Tag } from 'antd';
import type { ColumnsType } from 'antd/es/table';
import dayjs, { type Dayjs } from 'dayjs';
import updateLocale from 'dayjs/plugin/updateLocale';
import PermissionButton from '@/components/Buttons/PermissionButton';
import {
  listAncWeeksApi,
  pageAncWeekLinesApi,
  payAncWeekApi,
  settleAncWeekApi,
  type AncWeekBill,
  type AncWeekChannel,
  type AncWeekLine,
  type AncWeekResult,
  type AncWeekUnmatched,
} from '@/api/payroll';

const CHANNELS = [
  { label: '全部渠道', value: '' },
  { label: '抖音小时达', value: 'hour' },
  { label: '抖音旗舰店', value: 'flagship' },
];

const PAY_LABEL = ['未核算', '已核算', '已发放'];

/** 渠道周界：1 周一 … 7 周日。当前核算周从周六到周五。 */
const WEEK_START = 6;

dayjs.extend(updateLocale);

function commissionWeekStart(value: Dayjs) {
  const iso = value.day() === 0 ? 7 : value.day();
  const delta = (iso - WEEK_START + 7) % 7;
  return value.startOf('day').subtract(delta, 'day');
}

function weekText(value: Dayjs) {
  const start = commissionWeekStart(value);
  return `${start.format('YYYY-MM-DD')} 至 ${start.add(6, 'day').format('YYYY-MM-DD')}`;
}

function money(value?: number | null) {
  if (value == null) return '—';
  return Number(value).toFixed(2);
}

const billColumns: ColumnsType<AncWeekBill> = [
  { title: '主播', dataIndex: 'anchorName', width: 120 },
  { title: '订单', dataIndex: 'orderCount', width: 70 },
  { title: '单品提成', dataIndex: 'productCommission', width: 100, render: (value) => money(value) },
  { title: '周净销售额', dataIndex: 'weekNetGmv', width: 120, render: (value) => money(value) },
  { title: '额外提成', dataIndex: 'extraCommission', width: 100, render: (value) => money(value) },
  { title: '粉丝明细', dataIndex: 'fanRawCount', width: 90 },
  {
    title: '核对粉丝',
    dataIndex: 'fanCount',
    width: 100,
    render: (value, row) =>
      row.fanMismatch ? (
        <span>
          {value} <Tag color='warning'>有差异</Tag>
        </span>
      ) : (
        value
      ),
  },
  { title: '粉丝提成', dataIndex: 'fanCommission', width: 100, render: (value) => money(value) },
  { title: '合计', dataIndex: 'totalAmount', width: 100, render: (value) => money(value) },
  { title: '说明', dataIndex: 'remark', ellipsis: true },
];

const lineColumns: ColumnsType<AncWeekLine> = [
  { title: '子订单编号', dataIndex: 'subOrderNo', width: 180 },
  { title: '支付时间', dataIndex: 'payTime', width: 170 },
  { title: '主播', dataIndex: 'anchorName', width: 100 },
  { title: '选购商品', dataIndex: 'productName', ellipsis: true },
  { title: '标准品名', dataIndex: 'standardName', width: 140, ellipsis: true },
  { title: '商品分类', dataIndex: 'categoryLabel', width: 110 },
  { title: '数量', dataIndex: 'qty', width: 70 },
  { title: '净销售额', dataIndex: 'netAmount', width: 100, render: (value) => money(value) },
  { title: '单品提成', dataIndex: 'productCommission', width: 100, render: (value) => money(value) },
];

const unmatchedColumns: ColumnsType<AncWeekUnmatched> = [
  { title: '子订单编号', dataIndex: 'subOrderNo', width: 180 },
  { title: '支付时间', dataIndex: 'payTime', width: 170 },
  { title: '商品', dataIndex: 'productName', ellipsis: true },
  { title: '应付', dataIndex: 'payable', width: 90, render: (value) => money(value) },
  { title: '达人ID', dataIndex: 'talentId', width: 140 },
  { title: '原因', dataIndex: 'reason', ellipsis: true },
];

const WeekLines = memo(function WeekLines({ weekDate, channelCode }: { weekDate: string; channelCode: string }) {
  const [page, setPage] = useState(1);
  const [pageSize, setPageSize] = useState(10);
  const [total, setTotal] = useState(0);
  const [rows, setRows] = useState<AncWeekLine[]>([]);
  const [loading, setLoading] = useState(false);

  useEffect(() => {
    let cancelled = false;
    setLoading(true);
    void pageAncWeekLinesApi({ weekDate, channelCode, pageNum: page, pageSize })
      .then((res) => {
        if (cancelled) return;
        setRows(res?.rows ?? []);
        setTotal(res?.total ?? 0);
      })
      .finally(() => {
        if (!cancelled) setLoading(false);
      });
    return () => {
      cancelled = true;
    };
  }, [weekDate, channelCode, page, pageSize]);

  return (
    <Table<AncWeekLine>
      className='mt-4'
      rowKey={(row) => `${row.channelCode}-${row.subOrderNo}`}
      size='small'
      loading={loading}
      scroll={{ x: 1200 }}
      columns={lineColumns}
      dataSource={rows}
      pagination={{
        current: page,
        pageSize,
        total,
        showSizeChanger: true,
        onChange: (next, size) => {
          setPage(next);
          setPageSize(size);
        },
      }}
      locale={{ emptyText: '这一周还没有核算过的销售明细' }}
    />
  );
});

const AnchorWeekPage = memo(function AnchorWeekPage() {
  const { message, modal } = App.useApp();
  const [weekDate, setWeekDate] = useState<Dayjs>(() => commissionWeekStart(dayjs()));

  useLayoutEffect(() => {
    dayjs.updateLocale('zh-cn', { weekStart: WEEK_START });
    return () => {
      dayjs.updateLocale('zh-cn', { weekStart: 1 });
    };
  }, []);
  const [channelCode, setChannelCode] = useState('');
  const [result, setResult] = useState<AncWeekResult | null>(null);
  const [loading, setLoading] = useState(false);
  const [settling, setSettling] = useState(false);

  const payload = () => ({
    weekDate: weekDate.format('YYYY-MM-DD'),
    channelCode: channelCode || undefined,
  });

  const load = async () => {
    setLoading(true);
    try {
      setResult(await listAncWeeksApi(payload()));
    } finally {
      setLoading(false);
    }
  };

  useEffect(() => {
    void load().catch(() => undefined);
    // 打开页面时按今天所在周查一次已核算结果。
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, []);

  const settle = async (channel?: string) => {
    setSettling(true);
    try {
      const data = await settleAncWeekApi({
        weekDate: weekDate.format('YYYY-MM-DD'),
        channelCode: channel || channelCode || undefined,
      });
      const listed = await listAncWeeksApi(payload());
      setResult({ ...listed, unmatchedCount: data.unmatchedCount, unmatched: data.unmatched });
      message.success('本周已核算');
    } finally {
      setSettling(false);
    }
  };

  const pay = (channel: AncWeekChannel) => {
    modal.confirm({
      title: `发放${channel.channelName}这一周的提成？`,
      content: '发放之后，这一周的销售明细、售后退款、排班、粉丝和直播详情都不能再改，也不能重新核算。',
      onOk: async () => {
        const data = await payAncWeekApi({
          weekDate: weekDate.format('YYYY-MM-DD'),
          channelCode: channel.channelCode,
        });
        if (channelCode) {
          setResult(data);
        } else {
          const paid = data.channels?.[0];
          setResult((prev) =>
            prev
              ? {
                  ...prev,
                  channels: prev.channels.map((item) =>
                    item.channelCode === channel.channelCode && paid ? paid : item,
                  ),
                }
              : data,
          );
        }
        message.success('提成已发放');
      },
    });
  };

  const allPaid = !!result?.channels.length && result.channels.every((item) => item.payStatus === 2);

  return (
    <div className='flex flex-col gap-4'>
      <Card>
        <div className='flex flex-wrap items-center gap-3'>
          <DatePicker
            className='w-64'
            picker='week'
            value={weekDate}
            allowClear={false}
            format={(value) => weekText(value)}
            onChange={(value) => value && setWeekDate(commissionWeekStart(value))}
          />
          <Select
            className='w-40'
            value={channelCode}
            options={CHANNELS}
            onChange={setChannelCode}
          />
          <Button
            loading={loading}
            onClick={() => void load()}
          >
            查看已核算
          </Button>
          <PermissionButton
            perm='payroll:anchor:edit'
            type='primary'
            loading={settling}
            disabled={allPaid}
            onClick={() => void settle()}
          >
            重新核算
          </PermissionButton>
        </div>
        <p className='mt-3 mb-0 text-sm text-neutral-500'>
          按周六至周五选择核算周。核算后可以查看每笔销售明细的单品提成，确认后发放。发放之后，这一周的销售明细、退款、排班、粉丝和直播详情不能再改，也不能重新核算。
        </p>
      </Card>
      {result && (result.unmatchedCount ?? 0) > 0 && (
        <Alert
          type='warning'
          showIcon
          title={`${result.unmatchedCount} 笔直播订单没有归属，不进入任何人的提成`}
        />
      )}
      {result?.channels.map((channel) => (
        <Card
          key={channel.channelCode}
          title={`${channel.channelName}　${channel.weekStart} 至 ${channel.weekEnd}（${channel.weekLabel}）`}
          extra={
            <div className='flex flex-wrap items-center gap-2'>
              <Tag color={channel.payStatus === 2 ? 'success' : channel.payStatus === 1 ? 'processing' : 'default'}>
                {PAY_LABEL[channel.payStatus ?? 0]}
              </Tag>
              {channel.payStatus === 2 && channel.paidAt ? (
                <span className='text-sm text-neutral-500'>
                  {channel.paidBy} {channel.paidAt}
                </span>
              ) : null}
              <PermissionButton
                perm='payroll:anchor:edit'
                loading={settling}
                disabled={channel.payStatus === 2}
                onClick={() => void settle(channel.channelCode)}
              >
                重新核算
              </PermissionButton>
              <PermissionButton
                perm='payroll:anchor:edit'
                type='primary'
                disabled={channel.payStatus !== 1}
                onClick={() => pay(channel)}
              >
                发放提成
              </PermissionButton>
            </div>
          }
        >
          <Table<AncWeekBill>
            rowKey='anchorId'
            size='small'
            pagination={false}
            scroll={{ x: 1100 }}
            columns={billColumns}
            dataSource={channel.bills ?? []}
            locale={{ emptyText: '这一周还没有核算结果' }}
          />
          <WeekLines
            key={`${channel.channelCode}-${channel.weekStart}-${channel.payStatus}`}
            weekDate={weekDate.format('YYYY-MM-DD')}
            channelCode={channel.channelCode}
          />
        </Card>
      ))}
      {result && (result.unmatched?.length ?? 0) > 0 && (
        <Card title='未归属订单'>
          <Table<AncWeekUnmatched>
            rowKey='subOrderNo'
            size='small'
            pagination={false}
            scroll={{ x: 900 }}
            columns={unmatchedColumns}
            dataSource={result.unmatched}
          />
        </Card>
      )}
    </div>
  );
});

export default AnchorWeekPage;
