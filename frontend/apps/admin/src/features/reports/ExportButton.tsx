import { DownloadOutlined } from '@ant-design/icons';
import { useMutation, useQuery } from '@tanstack/react-query';
import { ApiError, unwrapResponse } from '@tms/api-client';
import { FieldErrorsAlert } from '@tms/ui';
import { Alert, Button, Space } from 'antd';
import { api } from '../../lib/api';
import { periodQuery, type ReportFilter } from './reportsApi';
import { REPORTS_VI } from './vi';

/** Tạo file Excel rồi hỏi {@code /exports/{id}} tới khi có đường tải (Đ-44). */
export function ExportButton({ filter }: { readonly filter: ReportFilter }) {
  const start = useMutation({
    mutationFn: async () =>
      unwrapResponse(
        await api.GET('/api/v1/reports/operations/export', {
          params: { query: { ...periodQuery(filter), groupBy: filter.groupBy } },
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
    <Space wrap>
      <Button
        icon={<DownloadOutlined aria-hidden />}
        loading={start.isPending || (Boolean(jobId) && job.data?.status !== 'DONE' && !failed)}
        onClick={() => {
          start.mutate();
        }}
      >
        {REPORTS_VI.export}
      </Button>
      <FieldErrorsAlert problem={start.error instanceof ApiError ? start.error.problem : null} />
      {job.data?.status === 'DONE' && job.data.downloadUrl ? (
        <Alert
          type="success"
          title={REPORTS_VI.exportReady}
          action={
            <Button type="link" href={job.data.downloadUrl}>
              {REPORTS_VI.download}
            </Button>
          }
        />
      ) : null}
      {failed ? <Alert type="error" title={REPORTS_VI.exportFailed} /> : null}
    </Space>
  );
}
