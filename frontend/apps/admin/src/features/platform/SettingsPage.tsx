import { DeleteOutlined, PlusOutlined, SettingOutlined } from '@ant-design/icons';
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
  Space,
  Switch,
  Table,
  Tag,
  Typography,
} from 'antd';
import { useState } from 'react';
import { api } from '../../lib/api';
import { LoadErrorAlert } from '../../lib/LoadErrorAlert';
import { PageTitle } from '../../lib/PageTitle';
import { IntegrationsCard } from './IntegrationsCard';
import { PLATFORM_VI } from './vi';

type SettingItem = components['schemas']['SettingItem'];

interface ShiftTypeRow {
  readonly code: string;
  readonly start: string;
  readonly end: string;
  readonly breakMinutes: number;
}

/** Nhãn tiếng Việt cho giá trị liệt kê của tham số; chuỗi khác giữ nguyên. */
function enumLabel(value: string): string {
  const labels: Partial<Record<string, string>> = PLATFORM_VI.settings.options;
  return labels[value] ?? value;
}

function isShiftTypeRow(v: unknown): v is ShiftTypeRow {
  if (typeof v !== 'object' || v === null) {
    return false;
  }
  const rec = v as Record<string, unknown>;
  return (
    typeof rec['code'] === 'string' &&
    typeof rec['start'] === 'string' &&
    typeof rec['end'] === 'string' &&
    typeof rec['breakMinutes'] === 'number'
  );
}

function toShiftRows(value: unknown): ShiftTypeRow[] {
  if (!Array.isArray(value)) {
    return [];
  }
  return value.filter(isShiftTypeRow);
}

function formatDefaultValue(item: SettingItem): string {
  const v: unknown = item.defaultValue;
  if (v === null || v === undefined || v === '') {
    return '—';
  }
  const meta = item.key ? PLATFORM_VI.settings.items[item.key] : undefined;
  if (item.type === 'BOOLEAN') {
    return v === true || v === 'true' ? PLATFORM_VI.common.yes : PLATFORM_VI.common.no;
  }
  if (item.type === 'INTEGER') {
    const text = typeof v === 'number' || typeof v === 'string' ? String(v) : '—';
    return meta?.unit ? `${text} ${meta.unit}` : text;
  }
  if (item.type === 'INTEGER_LIST' || item.type === 'UUID_LIST') {
    return Array.isArray(v) && v.length > 0 ? v.map(String).join(', ') : '—';
  }
  if (item.type === 'OBJECT_LIST') {
    const shifts = toShiftRows(v);
    if (shifts.length > 0) {
      return shifts
        .map((s) => {
          const name = PLATFORM_VI.settings.shiftEditor.knownCodes[s.code] ?? s.code;
          return `${name} (${s.start}–${s.end}, ${String(s.breakMinutes)} ${PLATFORM_VI.settings.shiftEditor.breakSuffix})`;
        })
        .join('; ');
    }
    return Array.isArray(v) && v.length === 0 ? '—' : JSON.stringify(v);
  }
  if (typeof v === 'string') {
    return v.length > 0 ? enumLabel(v) : '—';
  }
  return JSON.stringify(v);
}

export function SettingsPage() {
  const qc = useQueryClient();
  const { message, modal } = AntdApp.useApp();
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

  /** Khoá ảnh hưởng bảng kê thật sự đổi giá trị; gõ rồi trả lại như cũ thì không hỏi. */
  const changedBilling = (settingsQuery.data ?? []).filter(
    (item) =>
      item.affectsBilling &&
      item.key !== undefined &&
      item.key in edits &&
      JSON.stringify(edits[item.key]) !== JSON.stringify(item.value),
  );

  const save = () => {
    if (changedBilling.length === 0) {
      saveMutation.mutate();
      return;
    }
    const names = changedBilling.map(
      (item) => PLATFORM_VI.settings.items[item.key ?? '']?.label ?? item.key,
    );
    modal.confirm({
      title: PLATFORM_VI.settings.billingConfirmTitle,
      content: `${PLATFORM_VI.settings.billingConfirm} ${names.join('; ')}.`,
      okText: PLATFORM_VI.settings.billingConfirmOk,
      cancelText: PLATFORM_VI.settings.billingConfirmCancel,
      onOk: () => {
        saveMutation.mutate();
      },
    });
  };

  const renderControl = (item: SettingItem) => {
    const key = item.key ?? '';
    const meta = PLATFORM_VI.settings.items[key];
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
        <Space>
          <InputNumber
            disabled={!canEdit}
            {...(item.min !== undefined ? { min: item.min } : {})}
            {...(item.max !== undefined ? { max: item.max } : {})}
            value={typeof value === 'number' ? value : Number(value ?? 0)}
            onChange={(val) => {
              setEdits((prev) => ({ ...prev, [key]: val ?? 0 }));
            }}
          />
          {meta?.unit ? <Typography.Text type="secondary">{meta.unit}</Typography.Text> : null}
        </Space>
      );
    }
    if (item.type === 'ENUM' && item.allowedValues) {
      return (
        <Select
          disabled={!canEdit}
          style={{ width: 260 }}
          value={typeof value === 'string' ? value : ''}
          options={item.allowedValues.map((v) => ({ value: v, label: enumLabel(v) }))}
          onChange={(val) => {
            setEdits((prev) => ({ ...prev, [key]: val }));
          }}
        />
      );
    }
    if (item.type === 'OBJECT_LIST') {
      if (key === 'shift.types') {
        return (
          <ShiftTypesInput
            disabled={!canEdit}
            rows={toShiftRows(value)}
            onChange={(next) => {
              setEdits((prev) => ({ ...prev, [key]: next }));
            }}
          />
        );
      }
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
        <Space orientation="vertical" size={2} style={{ width: '100%' }}>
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
          {meta?.unit ? (
            <Typography.Text type="secondary" style={{ fontSize: 12 }}>
              {meta.unit}
            </Typography.Text>
          ) : null}
        </Space>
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
    <>
      <Can permission="settings.manage">
        <IntegrationsCard />
      </Can>
      <Card
        title={<PageTitle icon={<SettingOutlined />}>{PLATFORM_VI.settings.title}</PageTitle>}
        extra={
          <Can permission="settings.manage">
            <Button type="primary" loading={saveMutation.isPending} onClick={save}>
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
        <LoadErrorAlert queries={[settingsQuery]} />
        <Table<SettingItem>
          rowKey={(r) => r.key ?? ''}
          loading={settingsQuery.isLoading}
          dataSource={settingsQuery.data ?? []}
          pagination={false}
          columns={[
            {
              title: PLATFORM_VI.settings.key,
              dataIndex: 'key',
              width: 340,
              render: (k: string | undefined, item) => {
                const key = k ?? '';
                const meta = PLATFORM_VI.settings.items[key];
                return (
                  <Space orientation="vertical" size={2}>
                    <Typography.Text strong>{meta?.label ?? key}</Typography.Text>
                    <Typography.Text code style={{ fontSize: 12 }}>
                      {key}
                    </Typography.Text>
                    {item.affectsBilling ? (
                      <Tag color="warning">{PLATFORM_VI.settings.affectsBilling}</Tag>
                    ) : null}
                  </Space>
                );
              },
            },
            {
              title: PLATFORM_VI.settings.value,
              render: (_, item) => renderControl(item),
            },
            {
              title: PLATFORM_VI.settings.defaultValue,
              width: 240,
              render: (_, item) => (
                <Typography.Text type="secondary">{formatDefaultValue(item)}</Typography.Text>
              ),
            },
          ]}
        />
      </Card>
    </>
  );
}

function ShiftTypesInput({
  rows,
  disabled,
  onChange,
}: {
  readonly rows: readonly ShiftTypeRow[];
  readonly disabled: boolean;
  readonly onChange: (next: ShiftTypeRow[]) => void;
}) {
  const S = PLATFORM_VI.settings.shiftEditor;
  const updateRow = (index: number, patch: Partial<ShiftTypeRow>) => {
    onChange(rows.map((r, i) => (i === index ? { ...r, ...patch } : r)));
  };

  return (
    <Space orientation="vertical" size={8} style={{ width: '100%' }}>
      {rows.map((row, idx) => (
        // khoá theo vị trí: mọi ô đều do props điều khiển, khoá theo nội dung làm mất ô đang gõ
        // eslint-disable-next-line @eslint-react/no-array-index-key
        <Space key={idx} wrap>
          <Input
            disabled={disabled}
            aria-label={S.code}
            placeholder={S.code}
            style={{ width: 110 }}
            value={row.code}
            onChange={(e) => {
              updateRow(idx, { code: e.target.value.toUpperCase() });
            }}
          />
          <Input
            type="time"
            disabled={disabled}
            aria-label={S.start}
            style={{ width: 120 }}
            value={row.start}
            onChange={(e) => {
              updateRow(idx, { start: e.target.value });
            }}
          />
          <span>→</span>
          <Input
            type="time"
            disabled={disabled}
            aria-label={S.end}
            style={{ width: 120 }}
            value={row.end}
            onChange={(e) => {
              updateRow(idx, { end: e.target.value });
            }}
          />
          <InputNumber
            disabled={disabled}
            aria-label={S.breakMinutes}
            min={0}
            max={360}
            style={{ width: 90 }}
            value={row.breakMinutes}
            onChange={(val) => {
              updateRow(idx, { breakMinutes: val ?? 0 });
            }}
          />
          <Typography.Text type="secondary" style={{ fontSize: 12 }}>
            {S.breakSuffix}
          </Typography.Text>
          {!disabled && rows.length > 1 ? (
            <Button
              size="small"
              danger
              icon={<DeleteOutlined aria-hidden />}
              onClick={() => {
                onChange(rows.filter((_, i) => i !== idx));
              }}
            >
              {S.removeShift}
            </Button>
          ) : null}
        </Space>
      ))}
      {!disabled ? (
        <Button
          size="small"
          icon={<PlusOutlined aria-hidden />}
          onClick={() => {
            onChange([
              ...rows,
              {
                code: `SHIFT_${String(rows.length + 1)}`,
                start: '08:00',
                end: '17:00',
                breakMinutes: 60,
              },
            ]);
          }}
        >
          {S.addShift}
        </Button>
      ) : null}
    </Space>
  );
}

/** Dự phòng cho tham số `OBJECT_LIST` khác nếu thêm về sau. */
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
