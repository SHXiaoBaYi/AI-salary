import { memo, useRef, useState } from 'react';
import type { ActionType, ProColumnType } from '@ant-design/pro-components';
import { App, Form, Input, InputNumber, Modal, Select, Switch } from 'antd';
import BaseProTable from '@/components/BaseProTable';
import ActionButtons from '@/components/Buttons/ActionButtons';
import PermissionButton from '@/components/Buttons/PermissionButton';
import tools from '@/utils/tools';
import { deleteAncMapApi, pageAncMapsApi, saveAncMapApi, type AncProductMap } from '@/api/payroll';

const KINDS = [
  { label: '关键字', value: 'keyword' },
  { label: '别名', value: 'alias' },
  { label: '标准品名', value: 'piece' },
  { label: '现切', value: 'meat' },
];

const CATEGORIES = [
  { label: '精品系列', value: 'premium' },
  { label: '冷鲜系列', value: 'cold' },
  { label: '组合系列', value: 'combo' },
  { label: '熟食系列', value: 'cooked' },
  { label: '果蔬系列', value: 'produce' },
  { label: '其他', value: 'other' },
];

const GRAM_MODES = [
  { label: '肉重', value: 'meat' },
  { label: '按件', value: 'piece' },
  { label: '不取克重', value: 'none' },
];

const AnchorMapPage = memo(function AnchorMapPage() {
  const { message } = App.useApp();
  const actionRef = useRef<ActionType>(null);
  const [open, setOpen] = useState(false);
  const [editing, setEditing] = useState<AncProductMap | null>(null);
  const [saving, setSaving] = useState(false);
  const [form] = Form.useForm();

  const openForm = (row?: AncProductMap) => {
    setEditing(row ?? null);
    form.setFieldsValue({
      sortNo: row?.sortNo ?? 100,
      ruleKind: row?.ruleKind || 'keyword',
      keyword: row?.keyword || '',
      unlessKeyword: row?.unlessKeyword || '',
      standardName: row?.standardName || '',
      category: row?.category || 'cold',
      gramMode: row?.gramMode || 'meat',
      status: row ? row.status === 0 : true,
      remark: row?.remark || '',
    });
    setOpen(true);
  };

  const save = async () => {
    const values = await form.validateFields();
    setSaving(true);
    try {
      await saveAncMapApi({
        id: editing?.id,
        sortNo: values.sortNo ?? 0,
        ruleKind: values.ruleKind,
        keyword: values.keyword,
        unlessKeyword: values.unlessKeyword,
        standardName: values.standardName,
        category: values.category,
        gramMode: values.gramMode,
        status: values.status ? 0 : 1,
        remark: values.remark,
      });
      message.success('映射已保存');
      setOpen(false);
      actionRef.current?.reload();
    } finally {
      setSaving(false);
    }
  };

  const columns: ProColumnType<AncProductMap>[] = [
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
              confirmTitle: '删除这条映射？',
              onClick: async () => {
                await deleteAncMapApi(row.id);
                message.success('已删除');
                actionRef.current?.reload();
              },
            },
          ]}
        />
      ),
    },
    { title: '排序', dataIndex: 'sortNo', width: 80, search: false },
    {
      title: '类型',
      dataIndex: 'ruleKind',
      width: 110,
      search: false,
      render: (_, row) => row.ruleKindLabel,
    },
    { title: '关键字', dataIndex: 'keyword', ellipsis: true },
    { title: '排除', dataIndex: 'unlessKeyword', width: 120, search: false, ellipsis: true },
    { title: '标准品名', dataIndex: 'standardName', width: 140, search: false, ellipsis: true },
    {
      title: '分类',
      dataIndex: 'category',
      width: 110,
      valueType: 'select',
      fieldProps: { options: CATEGORIES, allowClear: true },
      render: (_, row) => row.categoryLabel,
    },
    {
      title: '克重',
      dataIndex: 'gramMode',
      width: 110,
      search: false,
      render: (_, row) => row.gramModeLabel,
    },
    { title: '说明', dataIndex: 'remark', search: false, ellipsis: true },
  ];

  return (
    <>
      <BaseProTable<AncProductMap>
        actionRef={actionRef}
        rowKey='id'
        columns={columns}
        headerTitle='商品映射'
        toolBarRender={() => [
          <PermissionButton
            key='add'
            perm='payroll:anchor:edit'
            type='primary'
            onClick={() => openForm()}
          >
            新增映射
          </PermissionButton>,
        ]}
        request={async (params) => {
          const query = tools.handleSearchParams(params);
          const res = await pageAncMapsApi({ ...query, pageSize: params.pageSize || 50 });
          return { data: res?.rows ?? [], total: res?.total ?? 0, success: true };
        }}
      />
      <Modal
        title={editing ? '编辑映射' : '新增映射'}
        open={open}
        confirmLoading={saving}
        onOk={() => void save()}
        onCancel={() => setOpen(false)}
        destroyOnHidden
      >
        <Form
          form={form}
          layout='vertical'
          className='mt-2'
        >
          <div className='grid grid-cols-2 gap-3'>
            <Form.Item
              name='sortNo'
              label='排序'
              extra='数字小的先命中'
            >
              <InputNumber
                className='w-full'
                precision={0}
              />
            </Form.Item>
            <Form.Item
              name='ruleKind'
              label='类型'
              rules={[{ required: true, message: '请选择类型' }]}
            >
              <Select options={KINDS} />
            </Form.Item>
          </div>
          <Form.Item
            name='keyword'
            label='关键字'
            extra='选购商品或规格里出现这个词就命中。标准品名、现切这两类可以不填。'
          >
            <Input maxLength={100} />
          </Form.Item>
          <Form.Item
            name='unlessKeyword'
            label='排除词'
          >
            <Input maxLength={100} />
          </Form.Item>
          <div className='grid grid-cols-2 gap-3'>
            <Form.Item
              name='standardName'
              label='标准品名'
              extra='对应单品标准里的品名，单价以标准为准'
            >
              <Input maxLength={200} />
            </Form.Item>
            <Form.Item
              name='category'
              label='分类'
            >
              <Select
                options={CATEGORIES}
                allowClear
              />
            </Form.Item>
          </div>
          <Form.Item
            name='gramMode'
            label='克重'
            rules={[{ required: true, message: '请选择克重算法' }]}
          >
            <Select options={GRAM_MODES} />
          </Form.Item>
          <Form.Item
            name='status'
            label='启用'
            valuePropName='checked'
          >
            <Switch />
          </Form.Item>
          <Form.Item
            name='remark'
            label='说明'
          >
            <Input.TextArea
              maxLength={500}
              rows={3}
            />
          </Form.Item>
        </Form>
      </Modal>
    </>
  );
});

export default AnchorMapPage;
