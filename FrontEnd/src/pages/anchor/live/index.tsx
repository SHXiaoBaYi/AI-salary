import { memo, useRef } from 'react';
import type { ActionType, ProColumnType } from '@ant-design/pro-components';
import { App, Tag } from 'antd';
import dayjs from 'dayjs';
import BaseProTable from '@/components/BaseProTable';
import ActionButtons from '@/components/Buttons/ActionButtons';
import tools from '@/utils/tools';
import { deleteAncLiveApi, pageAncLivesApi, type AncLiveSession } from '@/api/payroll';
import { AnchorExcelButton } from '@/pages/anchor/excel';

const AnchorLivePage = memo(function AnchorLivePage() {
  const { message } = App.useApp();
  const actionRef = useRef<ActionType>(null);

  const columns: ProColumnType<AncLiveSession>[] = [
    {
      title: '操作',
      valueType: 'option',
      width: 90,
      search: false,
      render: (_, row) =>
        row.commissionLocked ? (
          <Tag>已发放</Tag>
        ) : (
          <ActionButtons
            items={[
              {
                key: 'delete',
                label: '删除',
                perm: 'payroll:anchor:edit',
                confirmTitle: '删除这场直播详情？排班和新增粉丝里的这场人数会一起去掉。',
                onClick: async () => {
                  await deleteAncLiveApi(row.id);
                  message.success('已删除');
                  actionRef.current?.reload();
                },
              },
            ]}
          />
        ),
    },
    {
      title: '主播',
      dataIndex: 'anchorName',
      width: 120,
      render: (_, row) => (row.linked ? row.anchorName : <Tag color='warning'>未排班</Tag>),
    },
    { title: '店铺', dataIndex: 'channelLabel', width: 120, search: false },
    { title: '直播账号', dataIndex: 'accountName', width: 160, ellipsis: true },
    { title: '抖音号', dataIndex: 'douyinNo', width: 140, search: false },
    {
      title: '开播',
      dataIndex: 'liveRange',
      valueType: 'dateTimeRange',
      hideInTable: true,
      search: {
        transform: (value) => ({
          liveStartFrom: value?.[0] ? dayjs(value[0]).format('YYYY-MM-DD HH:mm:ss') : undefined,
          liveStartTo: value?.[1] ? dayjs(value[1]).format('YYYY-MM-DD HH:mm:ss') : undefined,
        }),
      },
    },
    { title: '开播', dataIndex: 'liveStart', width: 170, search: false },
    { title: '下播', dataIndex: 'liveEnd', width: 170, search: false },
    { title: '时长(分钟)', dataIndex: 'durationMinutes', width: 110, search: false },
    { title: '曝光人数', dataIndex: 'exposureUsers', width: 100, search: false },
    { title: '观看人数', dataIndex: 'watchUsers', width: 100, search: false },
    { title: '平均在线', dataIndex: 'avgOnline', width: 100, search: false },
    { title: '新增粉丝', dataIndex: 'newFanCount', width: 100, search: false },
    {
      title: '对应排班',
      dataIndex: 'scheduleStart',
      width: 280,
      search: false,
      render: (_, row) => (row.scheduleStart ? `${row.scheduleStart} 至 ${row.scheduleEnd ?? ''}` : '—'),
    },
  ];

  return (
    <BaseProTable<AncLiveSession>
      rowKey='id'
      actionRef={actionRef}
      columns={columns}
      scroll={{ x: 1860 }}
      headerTitle='直播详情'
      toolBarRender={() => [
        <AnchorExcelButton
          key='import'
          kind='live'
          onDone={() => actionRef.current?.reload()}
        />,
      ]}
      request={async (params) => {
        const res = await pageAncLivesApi(tools.handleSearchParams(params));
        return { data: res?.rows ?? [], total: res?.total ?? 0, success: true };
      }}
    />
  );
});

export default AnchorLivePage;
