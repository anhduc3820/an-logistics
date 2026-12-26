import { zodResolver } from '@hookform/resolvers/zod';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { ApiError, type components, unwrapResponse } from '@tms/api-client';
import { daysUntilDate, formatDate } from '@tms/domain';
import { Can, FieldErrorsAlert } from '@tms/ui';
import { App as AntdApp, Button, Card, Drawer, Form, Input, Select, Space, Table, Tag } from 'antd';
import { Controller, useForm } from 'react-hook-form';
import { z } from 'zod';
import { api } from '../../lib/api';
import { LoadErrorAlert } from '../../lib/LoadErrorAlert';
import { FLEET_VI } from './vi';

type ComplianceDocumentDto = components['schemas']['ComplianceDocumentDto'];
type ComplianceDocumentTypeDto = components['schemas']['ComplianceDocumentTypeDto'];
type VehicleDto = components['schemas']['VehicleDto'];

const docSchema = z.object({
  docType: z.string().min(1),
  docNo: z.string().optional(),
  issuedOn: z.string().optional(),
  expiresOn: z.string().optional(),
});

function expiryTag(expiresOn: string | undefined) {
  if (!expiresOn) {
    return null;
  }
  const days = daysUntilDate(expiresOn);
  if (days < 0) {
    return <Tag color="error">{FLEET_VI.vehicles.expiryExpired}</Tag>;
  }
  if (days <= 15) {
    return <Tag color="orange">{FLEET_VI.vehicles.expirySoon}</Tag>;
  }
  if (days <= 30) {
    return <Tag color="gold">{FLEET_VI.vehicles.expirySoon}</Tag>;
  }
  return <Tag color="success">{FLEET_VI.vehicles.expiryValid}</Tag>;
}

interface VehicleDocumentsDrawerProps {
  readonly vehicle: VehicleDto | null;
  readonly docTypes: readonly ComplianceDocumentTypeDto[];
  readonly onClose: () => void;
}

/** Giấy tờ của xe: xem hạn và thêm (MDM-02). */
export function VehicleDocumentsDrawer({
  vehicle,
  docTypes,
  onClose,
}: VehicleDocumentsDrawerProps) {
  const qc = useQueryClient();
  const { message } = AntdApp.useApp();
  const docsQuery = useQuery({
    queryKey: ['vehicle-docs', vehicle?.id],
    enabled: Boolean(vehicle?.id),
    queryFn: async () =>
      unwrapResponse(
        await api.GET('/api/v1/vehicles/{id}/documents', {
          params: { path: { id: vehicle?.id ?? '' } },
        }),
      ),
  });

  const docForm = useForm<z.infer<typeof docSchema>>({
    resolver: zodResolver(docSchema),
    defaultValues: { docType: 'INSPECTION' },
  });

  const addDocMutation = useMutation({
    mutationFn: async (values: z.infer<typeof docSchema>) =>
      unwrapResponse(
        await api.POST('/api/v1/vehicles/{id}/documents', {
          params: { path: { id: vehicle?.id ?? '' } },
          body: {
            docType: values.docType,
            ...(values.docNo ? { docNo: values.docNo } : {}),
            ...(values.issuedOn ? { issuedOn: values.issuedOn } : {}),
            ...(values.expiresOn ? { expiresOn: values.expiresOn } : {}),
          },
        }),
      ),
    onSuccess: async () => {
      void message.success(FLEET_VI.common.createdSuccess);
      docForm.reset({ docType: 'INSPECTION' });
      await qc.invalidateQueries({ queryKey: ['vehicle-docs', vehicle?.id] });
    },
  });

  const docTypeNameMap = new Map(docTypes.map((t) => [t.code ?? '', t.name ?? t.code ?? '']));

  const vehicleDocTypeOptions = docTypes
    .filter((t) => t.ownerType === 'VEHICLE' && !t.archivedAt)
    .map((t) => ({ value: t.code ?? '', label: t.name ?? t.code ?? '' }));

  return (
    <Drawer
      open={vehicle !== null}
      size="large"
      title={`${FLEET_VI.vehicles.documentsTitle}: ${vehicle?.plate ?? ''}`}
      onClose={() => {
        onClose();
      }}
    >
      <Can permission="fleet.write">
        <Card size="small" title={FLEET_VI.vehicles.addDocument} style={{ marginBottom: 16 }}>
          <FieldErrorsAlert
            problem={addDocMutation.error instanceof ApiError ? addDocMutation.error.problem : null}
          />
          <Form
            layout="inline"
            onFinish={() => {
              void docForm.handleSubmit((v) => {
                addDocMutation.mutate(v);
              })();
            }}
          >
            <Form.Item>
              <Controller
                name="docType"
                control={docForm.control}
                render={({ field }) => (
                  <Select {...field} style={{ width: 200 }} options={vehicleDocTypeOptions} />
                )}
              />
            </Form.Item>
            <Form.Item>
              <Controller
                name="docNo"
                control={docForm.control}
                render={({ field }) => (
                  <Input
                    {...field}
                    value={field.value ?? ''}
                    placeholder={FLEET_VI.vehicles.docNo}
                  />
                )}
              />
            </Form.Item>
            <Form.Item>
              <Controller
                name="expiresOn"
                control={docForm.control}
                render={({ field }) => (
                  <Input {...field} value={field.value ?? ''} type="date" style={{ width: 160 }} />
                )}
              />
            </Form.Item>
            <Form.Item>
              <Button type="primary" htmlType="submit" loading={addDocMutation.isPending}>
                {FLEET_VI.common.create}
              </Button>
            </Form.Item>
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
            render: (v: string | undefined) => (v ? (docTypeNameMap.get(v) ?? v) : '—'),
          },
          {
            title: FLEET_VI.vehicles.docNo,
            dataIndex: 'docNo',
            render: (v: string | undefined) => v ?? '—',
          },
          {
            title: FLEET_VI.vehicles.expiresOn,
            dataIndex: 'expiresOn',
            render: (v: string | undefined) => (
              <Space>
                <span>{formatDate(v)}</span>
                {expiryTag(v)}
              </Space>
            ),
          },
        ]}
      />
    </Drawer>
  );
}
