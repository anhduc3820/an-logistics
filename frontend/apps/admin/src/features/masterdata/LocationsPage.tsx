import { EnvironmentOutlined, PlusOutlined } from '@ant-design/icons';
import { zodResolver } from '@hookform/resolvers/zod';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { useNavigate } from '@tanstack/react-router';
import { ApiError, type components, unwrapResponse } from '@tms/api-client';
import { Can, FieldErrorsAlert, VersionConflictModal } from '@tms/ui';
import {
  App as AntdApp,
  AutoComplete,
  Button,
  Card,
  Col,
  Form,
  Input,
  InputNumber,
  Modal,
  Row,
  Slider,
  Space,
  Switch,
  Table,
  Tag,
  Typography,
} from 'antd';
import 'maplibre-gl/dist/maplibre-gl.css';
import { useEffect, useState } from 'react';
import { Controller, useForm, useWatch } from 'react-hook-form';
import { z } from 'zod';
import { api } from '../../lib/api';
import { useLocationMap } from './useMapLibre';
import { MASTERDATA_VI } from './vi';
import { PageTitle } from '../../lib/PageTitle';

type LocationView = components['schemas']['LocationView'];

const schema = z.object({
  name: z.string().trim().min(1, MASTERDATA_VI.common.nameRequired).max(200),
  addressText: z.string().trim().min(1, MASTERDATA_VI.locations.addressRequired).max(400),
  lat: z.number().min(-90).max(90),
  lng: z.number().min(-180).max(180),
  geofenceRadiusM: z.number().int().min(20).max(2000),
  contactName: z.string().max(120).optional(),
  contactPhone: z.string().max(30).optional(),
  accessNote: z.string().max(500).optional(),
  archived: z.boolean(),
});

type FormValues = z.infer<typeof schema>;

function LocationMapPicker({
  lat,
  lng,
  radiusM,
  onPick,
}: {
  readonly lat: number;
  readonly lng: number;
  readonly radiusM: number;
  readonly onPick: (lat: number, lng: number) => void;
}) {
  const containerRef = useLocationMap({ lat, lng, radiusM, onPick });
  return (
    <div>
      <div
        ref={containerRef}
        style={{
          width: '100%',
          height: 260,
          borderRadius: 6,
          border: '1px solid #d9d9d9',
          overflow: 'hidden',
        }}
      />
      <Typography.Text type="secondary" style={{ fontSize: 12 }}>
        {MASTERDATA_VI.locations.mapHint} ({MASTERDATA_VI.locations.osmAttribution})
      </Typography.Text>
    </div>
  );
}

export interface LocationsPageProps {
  readonly search?: string | undefined;
  readonly page: number;
}

export function LocationsPage({ search, page }: LocationsPageProps) {
  const navigate = useNavigate();
  const qc = useQueryClient();
  const { message } = AntdApp.useApp();
  const [modalOpen, setModalOpen] = useState(false);
  const [editing, setEditing] = useState<LocationView | null>(null);
  const [conflictOpen, setConflictOpen] = useState(false);
  const [geoInput, setGeoInput] = useState('');
  const [debouncedGeo, setDebouncedGeo] = useState('');

  useEffect(() => {
    const timer = window.setTimeout(() => {
      setDebouncedGeo(geoInput.trim());
    }, 400);
    return () => {
      window.clearTimeout(timer);
    };
  }, [geoInput]);

  const locationsQuery = useQuery({
    queryKey: ['locations', { search, page }],
    queryFn: async () =>
      unwrapResponse(
        await api.GET('/api/v1/locations', {
          params: {
            query: {
              ...(search ? { search } : {}),
              includeArchived: true,
              page,
              size: 20,
            },
          },
        }),
      ),
  });

  const geocodeQuery = useQuery({
    queryKey: ['geocode', debouncedGeo],
    enabled: debouncedGeo.length >= 3,
    queryFn: async () =>
      unwrapResponse(
        await api.GET('/api/v1/geocode', {
          params: { query: { q: debouncedGeo } },
        }),
      ),
  });

  const form = useForm<FormValues>({
    resolver: zodResolver(schema),
    defaultValues: {
      name: '',
      addressText: '',
      lat: 10.8231,
      lng: 106.6297,
      geofenceRadiusM: 200,
      archived: false,
    },
  });

  const lat = useWatch({ control: form.control, name: 'lat' });
  const lng = useWatch({ control: form.control, name: 'lng' });
  const radiusM = useWatch({ control: form.control, name: 'geofenceRadiusM' });

  const saveMutation = useMutation({
    mutationFn: async (values: FormValues) => {
      const base = {
        name: values.name,
        addressText: values.addressText,
        lat: values.lat,
        lng: values.lng,
        geofenceRadiusM: values.geofenceRadiusM,
        ...(values.contactName ? { contactName: values.contactName } : {}),
        ...(values.contactPhone ? { contactPhone: values.contactPhone } : {}),
        ...(values.accessNote ? { accessNote: values.accessNote } : {}),
      };
      if (editing?.id) {
        return unwrapResponse(
          await api.PUT('/api/v1/locations/{id}', {
            params: { path: { id: editing.id } },
            body: { ...base, archived: values.archived, version: editing.version ?? 0 },
          }),
        );
      }
      return unwrapResponse(await api.POST('/api/v1/locations', { body: base }));
    },
    onSuccess: async () => {
      void message.success(
        editing ? MASTERDATA_VI.common.savedSuccess : MASTERDATA_VI.common.createdSuccess,
      );
      setModalOpen(false);
      setEditing(null);
      await qc.invalidateQueries({ queryKey: ['locations'] });
    },
    onError: (err) => {
      if (err instanceof ApiError && err.code === 'VERSION_CONFLICT') {
        setConflictOpen(true);
      }
    },
  });

  const geocodeOptions = (geocodeQuery.data ?? []).map((c, idx) => ({
    value: `${String(idx)}::${c.name ?? c.addressText ?? ''}`,
    label: c.name ? `${c.name} — ${c.addressText ?? ''}` : (c.addressText ?? ''),
    candidate: c,
  }));

  return (
    <Card
      title={<PageTitle icon={<EnvironmentOutlined />}>{MASTERDATA_VI.locations.title}</PageTitle>}
      extra={
        <Can permission="masterdata.write">
          <Button
            type="primary"
            icon={<PlusOutlined aria-hidden />}
            onClick={() => {
              saveMutation.reset();
              setEditing(null);
              setGeoInput('');
              form.reset({
                name: '',
                addressText: '',
                lat: 10.8231,
                lng: 106.6297,
                geofenceRadiusM: 200,
                archived: false,
              });
              setModalOpen(true);
            }}
          >
            {MASTERDATA_VI.common.create}
          </Button>
        </Can>
      }
    >
      <Space style={{ marginBottom: 16 }}>
        <Input.Search
          allowClear
          defaultValue={search ?? ''}
          placeholder={MASTERDATA_VI.locations.searchPlaceholder}
          style={{ width: 320 }}
          onSearch={(val) => {
            void navigate({
              to: '/locations',
              search: { search: val.trim() || undefined, page: 0 },
            });
          }}
        />
      </Space>

      <Table<LocationView>
        rowKey={(r) => r.id ?? ''}
        loading={locationsQuery.isLoading}
        dataSource={locationsQuery.data?.items ?? []}
        pagination={{
          current: page + 1,
          pageSize: 20,
          total: locationsQuery.data?.total ?? 0,
          onChange: (p) => {
            void navigate({ to: '/locations', search: { search, page: p - 1 } });
          },
        }}
        columns={[
          { title: MASTERDATA_VI.common.name, dataIndex: 'name' },
          { title: MASTERDATA_VI.locations.addressText, dataIndex: 'addressText' },
          {
            title: MASTERDATA_VI.locations.geofenceRadiusM,
            dataIndex: 'geofenceRadiusM',
            render: (v: number | undefined) => (v !== undefined ? `${String(v)} m` : '200 m'),
          },
          {
            title: MASTERDATA_VI.common.status,
            dataIndex: 'archivedAt',
            render: (v: string | undefined) => (
              <Tag color={v ? 'default' : 'success'}>
                {v ? MASTERDATA_VI.common.archived : MASTERDATA_VI.common.active}
              </Tag>
            ),
          },
          {
            title: MASTERDATA_VI.common.actions,
            render: (_, row) => (
              <Can permission="masterdata.write">
                <Button
                  size="small"
                  onClick={() => {
                    saveMutation.reset();
                    setEditing(row);
                    setGeoInput('');
                    form.reset({
                      name: row.name ?? '',
                      addressText: row.addressText ?? '',
                      lat: row.lat ?? 10.8231,
                      lng: row.lng ?? 106.6297,
                      geofenceRadiusM: row.geofenceRadiusM ?? 200,
                      ...(row.contactName ? { contactName: row.contactName } : {}),
                      ...(row.contactPhone ? { contactPhone: row.contactPhone } : {}),
                      ...(row.accessNote ? { accessNote: row.accessNote } : {}),
                      archived: Boolean(row.archivedAt),
                    });
                    setModalOpen(true);
                  }}
                >
                  {MASTERDATA_VI.common.edit}
                </Button>
              </Can>
            ),
          },
        ]}
      />

      <Modal
        open={modalOpen}
        width={720}
        destroyOnHidden
        title={editing ? MASTERDATA_VI.locations.editTitle : MASTERDATA_VI.locations.createTitle}
        okText={MASTERDATA_VI.common.save}
        cancelText={MASTERDATA_VI.common.cancel}
        confirmLoading={saveMutation.isPending}
        onCancel={() => {
          setModalOpen(false);
        }}
        onOk={() => {
          void form.handleSubmit((v) => {
            saveMutation.mutate(v);
          })();
        }}
      >
        <FieldErrorsAlert
          problem={saveMutation.error instanceof ApiError ? saveMutation.error.problem : null}
        />
        <Form layout="vertical">
          <Form.Item label={MASTERDATA_VI.locations.geocodeLabel}>
            <AutoComplete
              value={geoInput}
              options={geocodeOptions}
              placeholder={MASTERDATA_VI.locations.geocodePlaceholder}
              showSearch={{
                onSearch: (val) => {
                  setGeoInput(val);
                },
              }}
              onSelect={(_, option) => {
                const c = option.candidate;
                setGeoInput(c.name ?? c.addressText ?? '');
                if (c.addressText) {
                  form.setValue('addressText', c.addressText);
                }
                if (c.lat !== undefined && c.lng !== undefined) {
                  form.setValue('lat', c.lat);
                  form.setValue('lng', c.lng);
                }
              }}
            />
          </Form.Item>

          <Row gutter={12}>
            <Col span={10}>
              <Form.Item
                label={MASTERDATA_VI.common.name}
                validateStatus={form.formState.errors.name ? 'error' : ''}
                help={form.formState.errors.name?.message}
              >
                <Controller
                  name="name"
                  control={form.control}
                  render={({ field }) => <Input {...field} />}
                />
              </Form.Item>
            </Col>
            <Col span={14}>
              <Form.Item
                label={MASTERDATA_VI.locations.addressText}
                validateStatus={form.formState.errors.addressText ? 'error' : ''}
                help={form.formState.errors.addressText?.message}
              >
                <Controller
                  name="addressText"
                  control={form.control}
                  render={({ field }) => <Input {...field} />}
                />
              </Form.Item>
            </Col>
          </Row>

          {modalOpen && (
            <Form.Item label={MASTERDATA_VI.locations.coordinates}>
              <LocationMapPicker
                lat={lat}
                lng={lng}
                radiusM={radiusM}
                onPick={(nextLat, nextLng) => {
                  form.setValue('lat', nextLat);
                  form.setValue('lng', nextLng);
                }}
              />
            </Form.Item>
          )}

          <Row gutter={12}>
            <Col span={8}>
              <Form.Item label={MASTERDATA_VI.locations.lat}>
                <Controller
                  name="lat"
                  control={form.control}
                  render={({ field }) => (
                    <InputNumber
                      style={{ width: '100%' }}
                      step={0.0001}
                      value={field.value}
                      onChange={(v) => {
                        field.onChange(v ?? 0);
                      }}
                    />
                  )}
                />
              </Form.Item>
            </Col>
            <Col span={8}>
              <Form.Item label={MASTERDATA_VI.locations.lng}>
                <Controller
                  name="lng"
                  control={form.control}
                  render={({ field }) => (
                    <InputNumber
                      style={{ width: '100%' }}
                      step={0.0001}
                      value={field.value}
                      onChange={(v) => {
                        field.onChange(v ?? 0);
                      }}
                    />
                  )}
                />
              </Form.Item>
            </Col>
            <Col span={8}>
              <Form.Item label={`${MASTERDATA_VI.locations.geofenceRadiusM}: ${String(radiusM)} m`}>
                <Controller
                  name="geofenceRadiusM"
                  control={form.control}
                  render={({ field }) => (
                    <Slider
                      min={20}
                      max={2000}
                      step={10}
                      value={field.value}
                      onChange={field.onChange}
                    />
                  )}
                />
              </Form.Item>
            </Col>
          </Row>

          {editing && (
            <Form.Item label={MASTERDATA_VI.common.archived}>
              <Controller
                name="archived"
                control={form.control}
                render={({ field }) => <Switch checked={field.value} onChange={field.onChange} />}
              />
            </Form.Item>
          )}
        </Form>
      </Modal>

      <VersionConflictModal
        open={conflictOpen}
        onCancel={() => {
          setConflictOpen(false);
        }}
        onReload={() => {
          setConflictOpen(false);
          setModalOpen(false);
          void qc.invalidateQueries({ queryKey: ['locations'] });
        }}
      />
    </Card>
  );
}
