import { DownloadOutlined } from '@ant-design/icons';
import { useMutation, useQuery } from '@tanstack/react-query';
import { ApiError, unwrapResponse } from '@tms/api-client';
import { FieldErrorsAlert } from '@tms/ui';
import { Alert, Button, Select, Space } from 'antd';
import { useState } from 'react';
import { api } from '../../lib/api';
import { SETTLEMENT_VI } from './vi';

type Format = 'xlsx' | 'pdf';

export function ExportBar({
  periodId,
  defaultTemplate,
}: {
  readonly periodId: string;
  readonly defaultTemplate: string;
}) {
  const [template, setTemplate] = useState(defaultTemplate);
  const [format, setFormat] = useState<Format>('xlsx');

  const start = useMutation({
    mutationFn: async () =>
      unwrapResponse(
        await api.GET('/api/v1/settlement/periods/{id}/export', {
          params: { path: { id: periodId }, query: { template, format } },
        }),
      ),
  });
  const jobId = start.data?.jobId;
  const job = useQuery({
    queryKey: ['exports', jobId],
    enabled: Boolean(jobId),
    queryFn: async () =>
      unwrapResponse(
        await api.GET('/api/v1/exports/{id}', { params: { path: { id: jobId ?? '' } } }),
      ),
    refetchInterval: (state) =>
      state.state.error ||
      state.state.data?.status === 'DONE' ||
      state.state.data?.status === 'FAILED'
        ? false
        : 1500,
  });
  const failed = job.data?.status === 'FAILED' || job.isError;

  return (
    <Space orientation="vertical" style={{ width: '100%' }}>
      <Space wrap>
        <Select
          aria-label={SETTLEMENT_VI.template}
          style={{ width: 180 }}
          value={template}
          onChange={setTemplate}
          options={[
            { value: 'STANDARD', label: SETTLEMENT_VI.templateStandard },
            { value: 'BY_STOP', label: SETTLEMENT_VI.templateByStop },
          ]}
        />
        <Select<Format>
          aria-label={SETTLEMENT_VI.format}
          style={{ width: 100 }}
          value={format}
          onChange={setFormat}
          options={[
            { value: 'xlsx', label: 'Excel' },
            { value: 'pdf', label: 'PDF' },
          ]}
        />
        <Button
          icon={<DownloadOutlined aria-hidden />}
          loading={start.isPending || (Boolean(jobId) && job.data?.status !== 'DONE' && !failed)}
          onClick={() => {
            start.mutate();
          }}
        >
          {SETTLEMENT_VI.export}
        </Button>
      </Space>
      <FieldErrorsAlert problem={start.error instanceof ApiError ? start.error.problem : null} />
      {job.data?.status === 'DONE' && job.data.downloadUrl ? (
        <Alert
          type="success"
          title={SETTLEMENT_VI.exportReady}
          action={
            <Button type="link" href={job.data.downloadUrl}>
              {SETTLEMENT_VI.download}
            </Button>
          }
        />
      ) : null}
      {failed ? <Alert type="error" title={SETTLEMENT_VI.exportFailed} /> : null}
    </Space>
  );
}
