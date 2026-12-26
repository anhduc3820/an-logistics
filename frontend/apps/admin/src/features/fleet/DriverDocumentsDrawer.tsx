import { zodResolver } from '@hookform/resolvers/zod';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { ApiError, type components, unwrapResponse } from '@tms/api-client';
import { formatDate } from '@tms/domain';
import { Can, FieldErrorsAlert } from '@tms/ui';
import { App as AntdApp, Button, Card, Drawer, Form, Input, Select, Space, Table, Tag } from 'antd';
import { Controller, useForm, useWatch } from 'react-hook-form';
import { z } from 'zod';
import { api } from '../../lib/api';
import { LoadErrorAlert } from '../../lib/LoadErrorAlert';
import { FLEET_VI } from './vi';

type ComplianceDocumentDto = components['schemas']['ComplianceDocumentDto'];
type DriverDto = components['schemas']['DriverDto'];

const licenseSchema = z.object({
  docNo: z.string().optional(),
  expiresOn: z.string().regex(/^\d{4}-\d{2}-\d{2}$/),
  licenseScheme: z.enum(['LAW_2024', 'LEGACY_2017']),
  licenseClasses: z.array(z.string()).min(1),
});

/** Hạng lái xe tải của từng chế độ; máy chủ từ chối hạng không thuộc chế độ đã chọn (BUG-010). */
const LICENSE_CLASSES = {
  LAW_2024: ['B', 'C1', 'C', 'BE', 'C1E', 'CE'],
  LEGACY_2017: ['B2', 'C', 'FB2', 'FC'],
} as const;

interface DriverDocumentsDrawerProps {
  readonly driver: DriverDto | null;
  readonly onClose: () => void;
}

/** Giấy phép lái xe của tài xế: xem và thêm (MDM-03). */
export function DriverDocumentsDrawer({ driver, onClose }: DriverDocumentsDrawerProps) {
  const qc = useQueryClient();
  const { message } = AntdApp.useApp();
  const docsQuery = useQuery({
    queryKey: ['driver-docs', driver?.id],
    enabled: Boolean(driver?.id),
    queryFn: async () =>
      unwrapResponse(
        await api.GET('/api/v1/drivers/{id}/documents', {
          params: { path: { id: driver?.id ?? '' } },
        }),
      ),
  });

  const licenseForm = useForm<z.infer<typeof licenseSchema>>({
    resolver: zodResolver(licenseSchema),
    defaultValues: { expiresOn: '2030-01-01', licenseScheme: 'LAW_2024', licenseClasses: ['C1'] },
  });
  const licenseScheme = useWatch({ control: licenseForm.control, name: 'licenseScheme' });

  const addLicenseMutation = useMutation({
    mutationFn: async (values: z.infer<typeof licenseSchema>) =>
      unwrapResponse(
        await api.POST('/api/v1/drivers/{id}/documents', {
          params: { path: { id: driver?.id ?? '' } },
          body: {
            docType: 'DRIVER_LICENSE',
            ...(values.docNo ? { docNo: values.docNo } : {}),
            expiresOn: values.expiresOn,
            licenseScheme: values.licenseScheme,
            licenseClasses: values.licenseClasses,
          },
        }),
      ),
    onSuccess: async () => {
      void message.success(FLEET_VI.common.createdSuccess);
      await qc.invalidateQueries({ queryKey: ['driver-docs', driver?.id] });
    },
  });

  return (
    <Drawer
      open={driver !== null}
      size="large"
      title={`${FLEET_VI.drivers.documentsTitle}: ${driver?.fullName ?? ''}`}
      onClose={() => {
        onClose();
      }}
    >
      <Can permission="fleet.write">
        <Card size="small" style={{ marginBottom: 16 }}>
          <FieldErrorsAlert
            problem={
              addLicenseMutation.error instanceof ApiError ? addLicenseMutation.error.problem : null
            }
          />
          <Form
            layout="vertical"
            onFinish={() => {
              void licenseForm.handleSubmit((v) => {
                addLicenseMutation.mutate(v);
              })();
            }}
          >
            <Form.Item label={FLEET_VI.drivers.licenseScheme}>
              <Controller
                name="licenseScheme"
                control={licenseForm.control}
                render={({ field }) => (
                  <Select
                    {...field}
                    onChange={(scheme: keyof typeof LICENSE_CLASSES) => {
                      field.onChange(scheme);
                      licenseForm.setValue('licenseClasses', []);
                    }}
                    options={Object.entries(FLEET_VI.drivers.schemes).map(([value, label]) => ({
                      value,
                      label,
                    }))}
                  />
                )}
              />
            </Form.Item>
            <Form.Item label={FLEET_VI.drivers.licenseClasses}>
              <Controller
                name="licenseClasses"
                control={licenseForm.control}
                render={({ field }) => (
                  <Select
                    {...field}
                    mode="multiple"
                    options={LICENSE_CLASSES[licenseScheme].map((c) => ({ value: c, label: c }))}
                  />
                )}
              />
            </Form.Item>
            <Space>
              <Form.Item label={FLEET_VI.vehicles.docNo}>
                <Controller
                  name="docNo"
                  control={licenseForm.control}
                  render={({ field }) => <Input {...field} value={field.value ?? ''} />}
                />
              </Form.Item>
              <Form.Item label={FLEET_VI.vehicles.expiresOn}>
                <Controller
                  name="expiresOn"
                  control={licenseForm.control}
                  render={({ field }) => <Input {...field} type="date" />}
                />
              </Form.Item>
            </Space>
            <Button type="primary" htmlType="submit" loading={addLicenseMutation.isPending}>
              {FLEET_VI.vehicles.addDocument}
            </Button>
          </Form>
        </Card>
      </Can>
      <LoadErrorAlert queries={[docsQuery]} />
      <Table<ComplianceDocumentDto>
        rowKey={(r) => r.id ?? ''}
        loading={docsQuery.isLoading}
        dataSource={docsQuery.data ?? []}
        pagination={false}
        columns={[
          {
            title: FLEET_VI.vehicles.docType,
            dataIndex: 'docType',
            render: (v: string | undefined) =>
              v === 'DRIVER_LICENSE' ? FLEET_VI.drivers.driverLicenseLabel : (v ?? '—'),
          },
          {
            title: FLEET_VI.drivers.licenseScheme,
            dataIndex: 'licenseScheme',
            render: (v: string | undefined) =>
              v && v in FLEET_VI.drivers.schemes
                ? FLEET_VI.drivers.schemes[v as keyof typeof FLEET_VI.drivers.schemes]
                : (v ?? '—'),
          },
          {
            title: FLEET_VI.drivers.licenseClasses,
            dataIndex: 'licenseClasses',
            render: (arr: string[] | undefined) => (
              <Space>
                {(arr ?? []).map((c) => (
                  <Tag key={c} color="blue">
                    {c}
                  </Tag>
                ))}
              </Space>
            ),
          },
          {
            title: FLEET_VI.vehicles.expiresOn,
            dataIndex: 'expiresOn',
            render: (v: string | undefined) => formatDate(v),
          },
        ]}
      />
    </Drawer>
  );
}
