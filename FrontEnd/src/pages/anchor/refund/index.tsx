import { memo, useRef, useState } from 'react';
import type { ActionType, ProColumnType } from '@ant-design/pro-components';
import { App, DatePicker, Form, Input, InputNumber, Modal, Tag } from 'antd';
import dayjs, { type Dayjs } from 'dayjs';
import BaseProTable from '@/components/BaseProTable';
import ActionButtons from '@/components/Buttons/ActionButtons';
import PermissionButton from '@/components/Buttons/PermissionButton';
import tools from '@/utils/tools';
import { deleteAncRefundApi, pageAncRefundsApi, saveAncRefundApi, type AncRefund } from '@/api/payroll';
import { AnchorExcelButton } from '@/pages/anchor/excel';

const AGREED = '同意退款，退款成功';

type FieldKind = 'text' | 'money' | 'time';

type RefundField = {
  name: keyof AncRefund;
  label: string;
  kind: FieldKind;
  width?: number;
  max?: number;
  span?: 2;
  required?: boolean;
  search?: boolean;
  area?: boolean;
};

/** 列顺序与抖店售后单导出一致。 */
const FIELDS: RefundField[] = [
  { name: 'afterSaleNo', label: '售后单号', kind: 'text', width: 180, max: 40, search: true },
  { name: 'orderNo', label: '订单号', kind: 'text', width: 180, max: 40, search: true },
  { name: 'subOrderNo', label: '商品单号', kind: 'text', width: 180, max: 40, required: true, search: true },
  { name: 'productName', label: '商品名称', kind: 'text', width: 240, max: 200, span: 2, search: true },
  { name: 'productId', label: '商品ID', kind: 'text', width: 180, max: 40 },
  { name: 'payableAmount', label: '应付金额（元）', kind: 'money', width: 120 },
  { name: 'freightAmount', label: '商品运费（元）', kind: 'money', width: 120 },
  { name: 'payDiscount', label: '支付优惠（元）', kind: 'text', width: 120, max: 32 },
  { name: 'taxAmount', label: '商品税费（元）', kind: 'money', width: 120 },
  { name: 'shipStatus', label: '商品发货状态', kind: 'text', width: 130, max: 32 },
  { name: 'afterSaleType', label: '售后类型', kind: 'text', width: 120, max: 32 },
  { name: 'refundGoodsAmount', label: '退商品金额（元）', kind: 'money', width: 140, required: true },
  { name: 'refundFreightAmount', label: '退运费金额（元）', kind: 'money', width: 130 },
  { name: 'refundPayDiscount', label: '退支付优惠（元）', kind: 'text', width: 130, max: 32 },
  { name: 'refundTaxAmount', label: '退税费金额（元）', kind: 'money', width: 130 },
  { name: 'afterSaleStatus', label: '售后状态', kind: 'text', width: 180, max: 64, required: true, search: true },
  { name: 'applyTime', label: '售后申请时间', kind: 'time', width: 170 },
  { name: 'refundMethod', label: '退款方式', kind: 'text', width: 110, max: 32 },
  { name: 'voucherUploaded', label: '是否已上传退款凭证', kind: 'text', width: 160, max: 16 },
  { name: 'afterSaleReason', label: '售后原因', kind: 'text', width: 180, max: 200, span: 2 },
  { name: 'reasonTag', label: '售后原因标签', kind: 'text', width: 140, max: 100 },
  { name: 'returnLogisticsNo', label: '退货物流单号', kind: 'text', width: 160, max: 64 },
  { name: 'returnException', label: '退货异常', kind: 'text', width: 110, max: 64 },
  { name: 'returnShipTime', label: '退货发货时间', kind: 'time', width: 170 },
  { name: 'returnLogisticsCompany', label: '退货物流公司', kind: 'text', width: 140, max: 64 },
  { name: 'autoDeadline', label: '自动处理截止时间', kind: 'time', width: 170 },
  { name: 'agreeTime', label: '同意售后申请时间', kind: 'time', width: 170 },
  { name: 'merchantRefundTime', label: '商家退款时间', kind: 'time', width: 170 },
  { name: 'arrivalTime', label: '用户到账时间', kind: 'time', width: 170 },
  { name: 'closeTime', label: '售后关闭时间', kind: 'time', width: 170 },
  { name: 'returnAddress', label: '商家退货地址', kind: 'text', width: 200, max: 255, span: 2 },
  { name: 'returnContact', label: '商家退货联系人姓名', kind: 'text', width: 160, max: 50 },
  { name: 'returnPhone', label: '商家退货联系人电话', kind: 'text', width: 160, max: 32 },
  { name: 'arbitrationStatus', label: '仲裁状态', kind: 'text', width: 110, max: 32 },
  { name: 'disputeParty', label: '纠纷责任方', kind: 'text', width: 120, max: 64 },
  { name: 'fastRefund', label: '是否极速退款', kind: 'text', width: 120, max: 8 },
  { name: 'rejectSignRefund', label: '是否拒签后退款', kind: 'text', width: 140, max: 8 },
  { name: 'shipLogisticsNo', label: '发货物流单号', kind: 'text', width: 160, max: 64 },
  { name: 'shipLogisticsStatus', label: '发货物流状态', kind: 'text', width: 130, max: 32 },
  { name: 'exchangeLogisticsNo', label: '换货物流单号', kind: 'text', width: 160, max: 64 },
  { name: 'returnLogisticsStatus', label: '退货物流状态', kind: 'text', width: 130, max: 32 },
  { name: 'finishTime', label: '售后完结时间', kind: 'time', width: 170 },
  { name: 'orderRemark', label: '订单备注', kind: 'text', width: 160, max: 500 },
  { name: 'buyerRemark', label: '用户售后说明', kind: 'text', width: 180, max: 500, span: 2 },
  { name: 'remark', label: '售后备注', kind: 'text', width: 160, max: 500, span: 2 },
  { name: 'operatorName', label: '操作人', kind: 'text', width: 220, max: 200, span: 2 },
  { name: 'negotiateLog', label: '协商记录', kind: 'text', width: 280, max: 1000, span: 2, area: true },
  { name: 'exchangeProduct', label: '换货商品信息', kind: 'text', width: 180, max: 200, span: 2 },
  { name: 'merchantCode', label: '商家编码', kind: 'text', width: 140, max: 40 },
  { name: 'shopName', label: '门店名称', kind: 'text', width: 140, max: 80 },
  { name: 'rowTag', label: '标签', kind: 'text', width: 100, max: 100 },
];

function money(value?: number | null) {
  if (value == null) return '';
  return Number(value).toFixed(2);
}

function show(row: AncRefund, field: RefundField) {
  const value = row[field.name];
  if (field.kind === 'money') return money(value as number | null | undefined);
  if (value == null || value === '') return '';
  return String(value);
}

const AnchorRefundPage = memo(function AnchorRefundPage() {
  const { message } = App.useApp();
  const actionRef = useRef<ActionType>(null);
  const [open, setOpen] = useState(false);
  const [editing, setEditing] = useState<AncRefund | null>(null);
  const [saving, setSaving] = useState(false);
  const [form] = Form.useForm();

  const openForm = (row?: AncRefund) => {
    setEditing(row ?? null);
    const values: Record<string, unknown> = {};
    for (const field of FIELDS) {
      const current = row?.[field.name];
      if (field.kind === 'time') {
        values[field.name] = current ? dayjs(String(current)) : undefined;
      } else if (field.kind === 'money') {
        values[field.name] = current ?? 0;
      } else {
        values[field.name] = current || (field.name === 'afterSaleStatus' && !row ? AGREED : '');
      }
    }
    form.setFieldsValue(values);
    setOpen(true);
  };

  const save = async () => {
    const values = await form.validateFields();
    setSaving(true);
    try {
      const at = (value?: Dayjs) => (value ? value.format('YYYY-MM-DD HH:mm:ss') : null);
      const payload: Partial<AncRefund> = { id: editing?.id };
      for (const field of FIELDS) {
        const raw = values[field.name];
        if (field.kind === 'time') {
          (payload as Record<string, unknown>)[field.name] = at(raw);
        } else {
          (payload as Record<string, unknown>)[field.name] = raw;
        }
      }
      payload.refundTime = at(values.arrivalTime);
      await saveAncRefundApi(payload);
      message.success('退款已保存');
      setOpen(false);
      actionRef.current?.reload();
    } finally {
      setSaving(false);
    }
  };

  const columns: ProColumnType<AncRefund>[] = [
    {
      title: '操作',
      valueType: 'option',
      width: 140,
      search: false,
      render: (_, row) =>
        row.commissionLocked ? (
          <Tag>已发放</Tag>
        ) : (
          <ActionButtons
            items={[
              { key: 'edit', label: '编辑', perm: 'payroll:anchor:edit', onClick: () => openForm(row) },
              {
                key: 'delete',
                label: '删除',
                perm: 'payroll:anchor:edit',
                confirmTitle: '删除这条售后退款？',
                onClick: async () => {
                  await deleteAncRefundApi(row.id);
                  message.success('已删除');
                  actionRef.current?.reload();
                },
              },
            ]}
          />
        ),
    },
    ...FIELDS.map((field): ProColumnType<AncRefund> => ({
      title: field.label,
      dataIndex: field.name,
      width: field.width,
      ellipsis: true,
      search: field.search ? undefined : false,
      render: (_, row) =>
        field.name === 'afterSaleStatus' ? (
          row.agreed ? (
            <Tag color='success'>{row.afterSaleStatus}</Tag>
          ) : (
            <Tag>{row.afterSaleStatus || '未填写'}</Tag>
          )
        ) : (
          show(row, field)
        ),
    })),
  ];

  return (
    <>
      <BaseProTable<AncRefund>
        rowKey='id'
        actionRef={actionRef}
        columns={columns}
        scroll={{ x: 7600 }}
        headerTitle='售后退款'
        toolBarRender={() => [
          <AnchorExcelButton
            key='import'
            kind='refund'
            onDone={() => actionRef.current?.reload()}
          />,
          <PermissionButton
            key='add'
            perm='payroll:anchor:edit'
            type='primary'
            onClick={() => openForm()}
          >
            新增退款
          </PermissionButton>,
        ]}
        request={async (params) => {
          const res = await pageAncRefundsApi(tools.handleSearchParams(params));
          return { data: res?.rows ?? [], total: res?.total ?? 0, success: true };
        }}
      />
      <Modal
        title={editing ? '编辑退款' : '新增退款'}
        open={open}
        width={960}
        confirmLoading={saving}
        onOk={() => void save()}
        onCancel={() => setOpen(false)}
        destroyOnHidden
      >
        <p className='mb-3 text-sm text-neutral-500'>
          列与抖店售后单导出一致。商品单号对销售明细的子订单编号。只有状态为「{AGREED}
          」的退商品金额，才会从周净销售额里扣掉。
        </p>
        <Form
          form={form}
          layout='vertical'
          className='grid max-h-[70vh] grid-cols-2 gap-x-4 overflow-y-auto pr-1'
        >
          {FIELDS.map((field) => (
            <Form.Item
              key={field.name}
              name={field.name}
              label={field.label}
              className={field.span === 2 ? 'col-span-2' : undefined}
              rules={field.required ? [{ required: true, message: `请填写${field.label}` }] : undefined}
            >
              {field.kind === 'money' ? (
                <InputNumber
                  min={0}
                  className='w-full'
                />
              ) : field.kind === 'time' ? (
                <DatePicker
                  showTime
                  className='w-full'
                />
              ) : field.area ? (
                <Input.TextArea
                  maxLength={field.max}
                  rows={3}
                />
              ) : (
                <Input
                  maxLength={field.max}
                  placeholder={field.name === 'afterSaleStatus' ? AGREED : undefined}
                />
              )}
            </Form.Item>
          ))}
        </Form>
      </Modal>
    </>
  );
});

export default AnchorRefundPage;
