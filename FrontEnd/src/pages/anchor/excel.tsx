import { memo, useState } from 'react';
import { App, Modal, Select, Upload } from 'antd';
import PermissionButton from '@/components/Buttons/PermissionButton';
import { downloadAncTemplateApi, importAncExcelApi, type AncImportResult } from '@/api/payroll';

const CHANNELS = [
  { label: '抖音小时达', value: 'hour' },
  { label: '抖音旗舰店', value: 'flagship' },
];

type Kind = 'host' | 'sale' | 'refund' | 'schedule' | 'fan' | 'live' | 'rate';

const FILES: Record<Kind, string> = {
  host: '主播导入模板.xlsx',
  sale: '销售明细导入模板.xlsx',
  refund: '售后退款导入模板.xlsx',
  schedule: '直播排班导入模板.xlsx',
  fan: '新增粉丝导入模板.xlsx',
  live: '直播详情导入模板.xlsx',
  rate: '单品标准导入模板.xlsx',
};

function describe(result: AncImportResult) {
  const lines = [`新增 ${result.inserted} 行，更新 ${result.updated} 行`];
  if (result.failed) lines.push(`失败 ${result.failed} 行`);
  if (result.products) lines.push(`同步品名 ${result.products} 个`);
  return lines.join('，');
}

export const AnchorExcelButton = memo(function AnchorExcelButton({
  kind,
  onDone,
  needChannel = false,
  acceptImages = false,
  label = '导入',
}: {
  kind: Kind;
  onDone: () => void;
  needChannel?: boolean;
  acceptImages?: boolean;
  label?: string;
}) {
  const { message, modal } = App.useApp();
  const [open, setOpen] = useState(false);
  const [channel, setChannel] = useState('hour');
  const [busy, setBusy] = useState(false);

  const finish = (result: AncImportResult) => {
    const detail = [...(result.notes ?? []), ...(result.errors ?? [])];
    if (detail.length) {
      modal.info({
        title: describe(result),
        content: (
          <div className='mt-2 max-h-64 overflow-auto text-sm'>
            {detail.map((item) => (
              <div key={item}>{item}</div>
            ))}
          </div>
        ),
      });
    } else {
      message.success(describe(result));
    }
    setOpen(false);
    onDone();
  };

  return (
    <>
      <PermissionButton
        perm='payroll:anchor:edit'
        onClick={() => setOpen(true)}
      >
        {label}
      </PermissionButton>
      <Modal
        title={acceptImages ? '导入排班图' : '导入'}
        open={open}
        footer={null}
        onCancel={() => setOpen(false)}
        destroyOnHidden
      >
        <div className='flex flex-col gap-3'>
          {acceptImages ? (
            <div className='overflow-x-auto rounded border border-neutral-200 text-xs'>
              <table className='w-full border-collapse text-center'>
                <thead>
                  <tr className='bg-sky-100'>
                    <th className='border border-neutral-200 px-2 py-1'>时间</th>
                    <th className='border border-neutral-200 px-2 py-1'>店铺</th>
                    <th className='border border-neutral-200 px-2 py-1'>11月21日</th>
                    <th className='border border-neutral-200 px-2 py-1'>11月22日</th>
                  </tr>
                </thead>
                <tbody>
                  <tr>
                    <td className='border border-neutral-200 px-2 py-1'>12:00-14:00</td>
                    <td className='border border-neutral-200 px-2 py-1'>旗舰店</td>
                    <td className='border border-neutral-200 px-2 py-1'>马雪琴</td>
                    <td className='border border-neutral-200 px-2 py-1'>马雪琴</td>
                  </tr>
                  <tr>
                    <td className='border border-neutral-200 px-2 py-1'>16:00-18:00</td>
                    <td className='border border-neutral-200 px-2 py-1'>小时达</td>
                    <td className='border border-neutral-200 px-2 py-1'>刘婉婉</td>
                    <td className='border border-neutral-200 px-2 py-1'>刘婉婉</td>
                  </tr>
                </tbody>
              </table>
            </div>
          ) : null}
          <PermissionButton
            perm='payroll:anchor:edit'
            onClick={() => void downloadAncTemplateApi(kind, FILES[kind])}
          >
            {acceptImages ? '下载同样版式的 Excel' : '下载模板'}
          </PermissionButton>
          <p className='text-sm text-neutral-500'>
            {acceptImages
              ? '把运营那张排班图直接传上来，png、jpg 都可以。也可以传同样版式的 Excel：时间、店铺，后面每天一列，格子里是主播姓名。全天培训、试播半小时、试播两小时不会当成班次。表里写了旗舰店或小时达就按格子里的店铺。'
              : '也可以直接上传抖店原始表、售后单或这份提成表。销售明细如果表里没有店铺，用下面选的渠道。'}
          </p>
          {needChannel ? (
            <label className='flex flex-col gap-1 text-sm text-neutral-600'>
              {acceptImages ? '格子里没写店铺时，用这个渠道' : '渠道'}
              <Select
                value={channel}
                options={CHANNELS}
                onChange={setChannel}
              />
            </label>
          ) : null}
          <Upload
            accept={acceptImages ? 'image/png,image/jpeg,image/webp,.png,.jpg,.jpeg,.webp,.xlsx' : '.xlsx'}
            maxCount={1}
            showUploadList={false}
            customRequest={() => undefined}
            beforeUpload={async (file) => {
              setBusy(true);
              try {
                const result = await importAncExcelApi(kind, file, needChannel ? channel : undefined);
                finish(result);
              } finally {
                setBusy(false);
              }
              return Upload.LIST_IGNORE;
            }}
          >
            <PermissionButton
              perm='payroll:anchor:edit'
              type='primary'
              loading={busy}
            >
              {acceptImages ? '选择排班图或 Excel' : '选择文件'}
            </PermissionButton>
          </Upload>
        </div>
      </Modal>
    </>
  );
});
