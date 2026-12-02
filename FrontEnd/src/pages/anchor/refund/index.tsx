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

function money(value?: number | null) {
  if (value == null) return '';
  return Number(value).toFixed(2);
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
    form.setFieldsValue({
      afterSaleNo: row?.afterSaleNo || '',
      orderNo: row?.orderNo || '',
      subOrderNo: row?.subOrderNo || '',
      productName: row?.productName || '',
      productId: row?.productId || '',
      payableAmount: row?.payableAmount ?? 0,
      freightAmount: row?.freightAmount ?? 0,
      shipStatus: row?.shipStatus || '',
      afterSaleType: row?.afterSaleType || '',
      refundGoodsAmount: row?.refundGoodsAmount ?? 0,
      refundFreightAmount: row?.refundFreightAmount ?? 0,
      afterSaleStatus: row?.afterSaleStatus || AGREED,
      applyTime: row?.applyTime ? dayjs(row.applyTime) : undefined,
      refundMethod: row?.refundMethod || '',
      afterSaleReason: row?.afterSaleReason || '',
      agreeTime: row?.agreeTime ? dayjs(row.agreeTime) : undefined,
      merchantRefundTime: row?.merchantRefundTime ? dayjs(row.merchantRefundTime) : undefined,
      arrivalTime: row?.arrivalTime ? dayjs(row.arrivalTime) : undefined,
      finishTime: row?.finishTime ? dayjs(row.finishTime) : undefined,
      merchantCode: row?.merchantCode || '',
      shopName: row?.shopName || '',
      remark: row?.remark || '',
    });
    setOpen(true);
  };

  const save = async () => {
    const values = await form.validateFields();
    setSaving(true);
    try {
      const at = (value?: Dayjs) => (value ? value.format('YYYY-MM-DD HH:mm:ss') : null);
      await saveAncRefundApi({
        id: editing?.id,
        afterSaleNo: values.afterSaleNo,
        orderNo: values.orderNo,
        subOrderNo: values.subOrderNo,
        productName: values.productName,
        productId: values.productId,
        payableAmount: values.payableAmount,
        freightAmount: values.freightAmount,
        shipStatus: values.shipStatus,
        afterSaleType: values.afterSaleType,
        refundGoodsAmount: values.refundGoodsAmount,
        refundFreightAmount: values.refundFreightAmount,
        afterSaleStatus: values.afterSaleStatus,
        applyTime: at(values.applyTime),
        refundMethod: values.refundMethod,
        afterSaleReason: values.afterSaleReason,
        agreeTime: at(values.agreeTime),
        merchantRefundTime: at(values.merchantRefundTime),
        arrivalTime: at(values.arrivalTime),
        finishTime: at(values.finishTime),
        merchantCode: values.merchantCode,
        shopName: values.shopName,
        refundTime: at(values.arrivalTime),
        remark: values.remark,
      });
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
      render: (_, row) => (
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
    { title: '售后单号', dataIndex: 'afterSaleNo', width: 180, ellipsis: true },
    { title: '订单号', dataIndex: 'orderNo', width: 180, ellipsis: true },
    { title: '商品单号', dataIndex: 'subOrderNo', width: 180, ellipsis: true },
    { title: '商品名称', dataIndex: 'productName', ellipsis: true },
    { title: '售后类型', dataIndex: 'afterSaleType', width: 120, search: false },
    {
      title: '退商品金额',
      dataIndex: 'refundGoodsAmount',
      width: 120,
      search: false,
      render: (_, row) => money(row.refundGoodsAmount),
    },
    {
      title: '退运费金额',
      dataIndex: 'refundFreightAmount',
      width: 110,
      search: false,
      render: (_, row) => money(row.refundFreightAmount),
    },
    {
      title: '售后状态',
      dataIndex: 'afterSaleStatus',
      width: 180,
      ellipsis: true,
      render: (_, row) =>
        row.agreed ? <Tag color='success'>{row.afterSaleStatus}</Tag> : <Tag>{row.afterSaleStatus || '未填写'}</Tag>,
    },
    { title: '售后申请时间', dataIndex: 'applyTime', width: 170, search: false },
    { title: '用户到账时间', dataIndex: 'arrivalTime', width: 170, search: false },
    { title: '售后原因', dataIndex: 'afterSaleReason', search: false, ellipsis: true },
  ];

  return (
    <>
      <BaseProTable<AncRefund>
        rowKey='id'
        actionRef={actionRef}
        columns={columns}
        scroll={{ x: 1880 }}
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
        width={880}
        confirmLoading={saving}
        onOk={() => void save()}
        onCancel={() => setOpen(false)}
        destroyOnHidden
      >
        <p className='mb-3 text-sm text-neutral-500'>
          与抖店售后单一致。商品单号对销售明细的子订单编号。只有状态为「{AGREED}」的退商品金额，才会从周净销售额里扣掉。
        </p>
        <Form
          form={form}
          layout='vertical'
          className='grid grid-cols-2 gap-x-4'
        >
          <Form.Item
            name='afterSaleNo'
            label='售后单号'
          >
            <Input maxLength={40} />
          </Form.Item>
          <Form.Item
            name='orderNo'
            label='订单号'
          >
            <Input maxLength={40} />
          </Form.Item>
          <Form.Item
            name='subOrderNo'
            label='商品单号'
            rules={[{ required: true, message: '请填写商品单号' }]}
          >
            <Input maxLength={40} />
          </Form.Item>
          <Form.Item
            name='productId'
            label='商品ID'
          >
            <Input maxLength={40} />
          </Form.Item>
          <Form.Item
            name='productName'
            label='商品名称'
            className='col-span-2'
          >
            <Input maxLength={200} />
          </Form.Item>
          <Form.Item
            name='payableAmount'
            label='应付金额（元）'
          >
            <InputNumber
              min={0}
              className='w-full'
            />
          </Form.Item>
          <Form.Item
            name='freightAmount'
            label='商品运费（元）'
          >
            <InputNumber
              min={0}
              className='w-full'
            />
          </Form.Item>
          <Form.Item
            name='refundGoodsAmount'
            label='退商品金额（元）'
            rules={[{ required: true, message: '请填写退商品金额' }]}
          >
            <InputNumber
              min={0}
              className='w-full'
            />
          </Form.Item>
          <Form.Item
            name='refundFreightAmount'
            label='退运费金额（元）'
          >
            <InputNumber
              min={0}
              className='w-full'
            />
          </Form.Item>
          <Form.Item
            name='shipStatus'
            label='商品发货状态'
          >
            <Input maxLength={32} />
          </Form.Item>
          <Form.Item
            name='afterSaleType'
            label='售后类型'
          >
            <Input maxLength={32} />
          </Form.Item>
          <Form.Item
            name='afterSaleStatus'
            label='售后状态'
            rules={[{ required: true, message: '请填写售后状态' }]}
          >
            <Input
              maxLength={64}
              placeholder={AGREED}
            />
          </Form.Item>
          <Form.Item
            name='refundMethod'
            label='退款方式'
          >
            <Input maxLength={32} />
          </Form.Item>
          <Form.Item
            name='applyTime'
            label='售后申请时间'
          >
            <DatePicker
              showTime
              className='w-full'
            />
          </Form.Item>
          <Form.Item
            name='agreeTime'
            label='同意售后申请时间'
          >
            <DatePicker
              showTime
              className='w-full'
            />
          </Form.Item>
          <Form.Item
            name='merchantRefundTime'
            label='商家退款时间'
          >
            <DatePicker
              showTime
              className='w-full'
            />
          </Form.Item>
          <Form.Item
            name='arrivalTime'
            label='用户到账时间'
          >
            <DatePicker
              showTime
              className='w-full'
            />
          </Form.Item>
          <Form.Item
            name='finishTime'
            label='售后完结时间'
          >
            <DatePicker
              showTime
              className='w-full'
            />
          </Form.Item>
          <Form.Item
            name='merchantCode'
            label='商家编码'
          >
            <Input maxLength={40} />
          </Form.Item>
          <Form.Item
            name='shopName'
            label='门店名称'
            className='col-span-2'
          >
            <Input maxLength={80} />
          </Form.Item>
          <Form.Item
            name='afterSaleReason'
            label='售后原因'
            className='col-span-2'
          >
            <Input maxLength={200} />
          </Form.Item>
          <Form.Item
            name='remark'
            label='售后备注'
            className='col-span-2'
          >
            <Input.TextArea
              maxLength={500}
              rows={2}
            />
          </Form.Item>
        </Form>
      </Modal>
    </>
  );
});

export default AnchorRefundPage;
