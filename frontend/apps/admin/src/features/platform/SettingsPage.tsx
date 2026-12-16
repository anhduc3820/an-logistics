import { SettingOutlined } from '@ant-design/icons';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { ApiError, type components, unwrapResponse } from '@tms/api-client';
import { Can, FieldErrorsAlert, usePermissions } from '@tms/ui';
import {
  Alert,
  App as AntdApp,
  Button,
  Card,
  Input,
  InputNumber,
  Select,
  Switch,
  Table,
  Typography,
} from 'antd';
import { useState } from 'react';
import { api } from '../../lib/api';
import { PLATFORM_VI } from './vi';
import { PageTitle } from '../../lib/PageTitle';

type SettingItem = components['schemas']['SettingItem'];

/** Nhãn tiếng Việt cho giá trị liệt kê của tham số; chuỗi khác giữ nguyên. */
function enumLabel(value: string): string {
  const labels: Partial<Record<string, string>> = PLATFORM_VI.settings.options;
  return labels[value] ?? value;
}

export function SettingsPage() {
  const qc = useQueryClient();
  const { message } = AntdApp.useApp();
  const { hasPermission } = usePermissions();
  const canEdit = hasPermission('settings.manage');
  const [edits, setEdits] = useState<Record<string, unknown>>({});

  const settingsQuery = useQuery({
    queryKey: ['settings'],
    queryFn: async () => unwrapResponse(await api.GET('/api/v1/settings')),
  });

  const saveMutation = useMutation({
    mutationFn: async () => {
      const merged: Record<string, unknown> = {};
      for (const item of settingsQuery.data ?? []) {
        if (item.key) {
          merged[item.key] = item.key in edits ? edits[item.key] : item.value;
        }
      }
      return unwrapResponse(
        await api.PUT('/api/v1/settings', {
          body: { values: merged },
        }),
      );
    },
    onSuccess: async () => {
      void message.success(PLATFORM_VI.common.savedSuccess);
      setEdits({});
      await qc.invalidateQueries({ queryKey: ['settings'] });
    },
  });

  const renderControl = (item: SettingItem) => {
    const key = item.key ?? '';
    const value = key in edits ? edits[key] : item.value;
    if (item.type === 'BOOLEAN') {
      return (
        <Switch
          disabled={!canEdit}
          checked={Boolean(value)}
          onChange={(checked) => {
            setEdits((prev) => ({ ...prev, [key]: checked }));
          }}
        />
      );
    }
    if (item.type === 'INTEGER') {
      return (
        <InputNumber
          disabled={!canEdit}
          {...(item.min !== undefined ? { min: item.min } : {})}
          {...(item.max !== undefined ? { max: item.max } : {})}
          value={typeof value === 'number' ? value : Number(value ?? 0)}
          onChange={(val) => {
            setEdits((prev) => ({ ...prev, [key]: val ?? 0 }));
          }}
        />
      );
    }
    if (item.type === 'ENUM' && item.allowedValues) {
      return (
        <Select
          disabled={!canEdit}
          style={{ width: 220 }}
          value={typeof value === 'string' ? value : ''}
          options={item.allowedValues.map((v) => ({ value: v, label: enumLabel(v) }))}
          onChange={(val) => {
            setEdits((prev) => ({ ...prev, [key]: val }));
          }}
        />
      );
    }
    if (item.type === 'OBJECT_LIST') {
      return (
        <JsonListInput
          disabled={!canEdit}
          value={value}
          onValid={(parsed) => {
            setEdits((prev) => ({ ...prev, [key]: parsed }));
          }}
        />
      );
    }
    if (item.type === 'INTEGER_LIST' || item.type === 'UUID_LIST') {
      const text = Array.isArray(value) ? value.join(', ') : '';
      return (
        <Input
          disabled={!canEdit}
          value={text}
          onChange={(e) => {
            const parts = e.target.value
              .split(',')
              .map((s) => s.trim())
              .filter(Boolean);
            setEdits((prev) => ({
              ...prev,
              [key]:
                item.type === 'INTEGER_LIST'
                  ? parts.map(Number).filter((n) => !Number.isNaN(n))
                  : parts,
            }));
          }}
        />
      );
    }
    return (
      <Input
        disabled={!canEdit}
        value={typeof value === 'string' ? value : ''}
        onChange={(e) => {
          setEdits((prev) => ({ ...prev, [key]: e.target.value }));
        }}
      />
    );
  };

  return (
    <Card
      title={<PageTitle icon={<SettingOutlined />}>{PLATFORM_VI.settings.title}</PageTitle>}
      extra={
        <Can permission="settings.manage">
          <Button
            type="primary"
            loading={saveMutation.isPending}
            onClick={() => {
              saveMutation.mutate();
            }}
          >
            {PLATFORM_VI.settings.saveAll}
          </Button>
        </Can>
      }
    >
      {!canEdit && (
        <Alert
          type="info"
          showIcon
          title={PLATFORM_VI.settings.readOnlyHint}
          style={{ marginBottom: 16 }}
        />
      )}
      <FieldErrorsAlert
        problem={saveMutation.error instanceof ApiError ? saveMutation.error.problem : null}
      />
      <Table<SettingItem>
        rowKey={(r) => r.key ?? ''}
        loading={settingsQuery.isLoading}
        dataSource={settingsQuery.data ?? []}
        pagination={false}
        columns={[
          {
            title: PLATFORM_VI.settings.key,
            dataIndex: 'key',
            render: (k: string | undefined) => <Typography.Text code>{k}</Typography.Text>,
          },
          {
            title: PLATFORM_VI.settings.value,
            render: (_, item) => renderControl(item),
          },
          {
            title: PLATFORM_VI.settings.defaultValue,
            dataIndex: 'defaultValue',
            render: (v: unknown) => (
              <Typography.Text type="secondary">
                {typeof v === 'string' ? enumLabel(v) : JSON.stringify(v)}
              </Typography.Text>
            ),
          },
        ]}
      />
    </Card>
  );
}

/** Danh sách đối tượng (vd. `shift.types`) sửa dạng JSON; chỉ đẩy lên khi chuỗi đang gõ là JSON mảng hợp lệ. */
function JsonListInput({
  value,
  disabled,
  onValid,
}: {
  readonly value: unknown;
  readonly disabled: boolean;
  readonly onValid: (parsed: unknown[]) => void;
}) {
  const [text, setText] = useState(() => JSON.stringify(value ?? [], null, 2));
  const [invalid, setInvalid] = useState(false);
  return (
    <Input.TextArea
      disabled={disabled}
      rows={6}
      status={invalid ? 'error' : ''}
      value={text}
      onChange={(e) => {
        setText(e.target.value);
        try {
          const parsed: unknown = JSON.parse(e.target.value);
          if (!Array.isArray(parsed)) {
            throw new Error('not an array');
          }
          setInvalid(false);
          onValid(parsed);
        } catch {
          setInvalid(true);
        }
      }}
    />
  );
}
