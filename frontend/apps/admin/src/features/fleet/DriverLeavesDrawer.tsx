import { zodResolver } from '@hookform/resolvers/zod';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { ApiError, type components, unwrapResponse } from '@tms/api-client';
import { formatDate } from '@tms/domain';
import { Can, FieldErrorsAlert } from '@tms/ui';
import { App as AntdApp, Button, Card, Drawer, Form, Input, Table } from 'antd';
import { Controller, useForm } from 'react-hook-form';
import { z } from 'zod';
import { api } from '../../lib/api';
import { LoadErrorAlert } from '../../lib/LoadErrorAlert';
import { FLEET_VI } from './vi';

type DriverDto = components['schemas']['DriverDto'];
type DriverLeaveDto = components['schemas']['DriverLeaveDto'];

const leaveSchema = z.object({
  fromDate: z.string().regex(/^\d{4}-\d{2}-\d{2}$/),
  toDate: z.string().regex(/^\d{4}-\d{2}-\d{2}$/),
  note: z.string().max(300).optional(),
});

interface DriverLeavesDrawerProps {
  readonly driver: DriverDto | null;
  readonly onClose: () => void;
}

/** Ngày nghỉ của tài xế: xem và thêm (MDM-03). */
export function DriverLeavesDrawer({ driver, onClose }: DriverLeavesDrawerProps) {
  const qc = useQueryClient();
  const { message } = AntdApp.useApp();
  const leavesQuery = useQuery({
    queryKey: ['driver-leaves', driver?.id],
    enabled: Boolean(driver?.id),
    queryFn: async () =>
      unwrapResponse(
        await api.GET('/api/v1/drivers/{id}/leaves', {
          params: { path: { id: driver?.id ?? '' } },
        }),
      ),
  });

  const leaveForm = useForm<z.infer<typeof leaveSchema>>({
    resolver: zodResolver(leaveSchema),
    defaultValues: { fromDate: '2026-07-01', toDate: '2026-07-02' },
  });

  const addLeaveMutation = useMutation({
    mutationFn: async (values: z.infer<typeof leaveSchema>) =>
      unwrapResponse(
        await api.POST('/api/v1/drivers/{id}/leaves', {
          params: { path: { id: driver?.id ?? '' } },
          body: {
            fromDate: values.fromDate,
            toDate: values.toDate,
            ...(values.note ? { note: values.note } : {}),
          },
        }),
      ),
    onSuccess: async () => {
      void message.success(FLEET_VI.common.createdSuccess);
      await qc.invalidateQueries({ queryKey: ['driver-leaves', driver?.id] });
    },
  });

  return (
    <Drawer
      open={driver !== null}
      size="large"
      title={`${FLEET_VI.drivers.leavesTitle}: ${driver?.fullName ?? ''}`}
      onClose={() => {
        onClose();
      }}
    >
      <Can permission="fleet.status">
        <Card size="small" title={FLEET_VI.drivers.addLeave} style={{ marginBottom: 16 }}>
          <FieldErrorsAlert
            problem={
              addLeaveMutation.error instanceof ApiError ? addLeaveMutation.error.problem : null
            }
          />
          <Form
            layout="inline"
            onFinish={() => {
              void leaveForm.handleSubmit((v) => {
                addLeaveMutation.mutate(v);
              })();
            }}
          >
            <Form.Item label={FLEET_VI.drivers.fromDate}>
              <Controller
                name="fromDate"
                control={leaveForm.control}
                render={({ field }) => <Input {...field} type="date" style={{ width: 160 }} />}
              />
            </Form.Item>
            <Form.Item label={FLEET_VI.drivers.toDate}>
              <Controller
                name="toDate"
                control={leaveForm.control}
                render={({ field }) => <Input {...field} type="date" style={{ width: 160 }} />}
              />
            </Form.Item>
            <Form.Item>
              <Controller
                name="note"
                control={leaveForm.control}
                render={({ field }) => (
                  <Input
                    {...field}
                    value={field.value ?? ''}
                    placeholder={FLEET_VI.vehicles.note}
                  />
                )}
              />
            </Form.Item>
            <Form.Item>
              <Button type="primary" htmlType="submit" loading={addLeaveMutation.isPending}>
                {FLEET_VI.common.create}
              </Button>
            </Form.Item>
          </Form>
        </Card>
      </Can>
      <LoadErrorAlert queries={[leavesQuery]} />
      <Table<DriverLeaveDto>
        rowKey={(r) => r.id ?? ''}
        loading={leavesQuery.isLoading}
        dataSource={leavesQuery.data ?? []}
        pagination={false}
        columns={[
          {
            title: FLEET_VI.drivers.fromDate,
            dataIndex: 'fromDate',
            render: (v: string | undefined) => formatDate(v),
          },
          {
            title: FLEET_VI.drivers.toDate,
            dataIndex: 'toDate',
            render: (v: string | undefined) => formatDate(v),
          },
          {
            title: FLEET_VI.vehicles.note,
            dataIndex: 'note',
            render: (v: string | undefined) => v ?? '—',
          },
        ]}
      />
    </Drawer>
  );
}
