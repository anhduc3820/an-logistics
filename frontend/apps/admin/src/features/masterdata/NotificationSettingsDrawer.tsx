import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { ApiError, unwrapResponse } from '@tms/api-client';
import { Can, FieldErrorsAlert, VersionConflictModal } from '@tms/ui';
import {
  App as AntdApp,
  Button,
  Checkbox,
  Drawer,
  Form,
  Select,
  Space,
  Switch,
  Typography,
} from 'antd';
import { useState } from 'react';
import { z } from 'zod';
import { api } from '../../lib/api';
import { MASTERDATA_VI } from './vi';

const EVENTS = ['PICKED_UP', 'DELIVERED', 'DELIVERY_FAILED', 'STATEMENT_READY'] as const;
const MAX_EMAILS = 5;

export const notificationFormSchema = z
  .object({
    emailEnabled: z.boolean(),
    emails: z.array(z.string().trim().toLowerCase().pipe(z.email())).max(MAX_EMAILS),
    events: z.array(z.enum(EVENTS)),
  })
  .refine((v) => !v.emailEnabled || v.emails.length > 0);

interface Props {
  readonly customerId: string | null;
  readonly customerName: string;
  readonly onClose: () => void;
}

/** PLT-07: bật email, danh sách nhận và các sự việc gửi cho khách hợp đồng (Đ-47). */
export function NotificationSettingsDrawer({ customerId, customerName, onClose }: Props) {
  const text = MASTERDATA_VI.customers.notifications;
  const qc = useQueryClient();
  const { message } = AntdApp.useApp();
  const [conflictOpen, setConflictOpen] = useState(false);
  const [draft, setDraft] = useState<{
    key: string;
    emailEnabled: boolean;
    emails: string[];
    events: string[];
  } | null>(null);
  const [invalid, setInvalid] = useState(false);

  const query = useQuery({
    queryKey: ['customer-notification-settings', customerId],
    enabled: customerId !== null,
    queryFn: async () =>
      unwrapResponse(
        await api.GET('/api/v1/customers/{id}/notification-settings', {
          params: { path: { id: customerId ?? '' } },
        }),
      ),
  });

  const server = query.data;
  const key = `${customerId ?? ''}:${String(server?.version ?? '')}`;
  const current =
    draft?.key === key
      ? draft
      : {
          key,
          emailEnabled: server?.emailEnabled ?? false,
          emails: server?.emails ?? [],
          events: server?.events ?? [],
        };

  const save = useMutation({
    mutationFn: async () => {
      const parsed = notificationFormSchema.safeParse(current);
      if (!parsed.success) {
        setInvalid(true);
        return null;
      }
      setInvalid(false);
      return unwrapResponse(
        await api.PUT('/api/v1/customers/{id}/notification-settings', {
          params: { path: { id: customerId ?? '' } },
          body: { ...parsed.data, version: server?.version ?? 0 },
        }),
      );
    },
    onSuccess: async (saved) => {
      if (!saved) {
        return;
      }
      void message.success(MASTERDATA_VI.common.savedSuccess);
      await qc.invalidateQueries({ queryKey: ['customer-notification-settings', customerId] });
      await qc.invalidateQueries({ queryKey: ['customers'] });
    },
    onError: (err) => {
      if (err instanceof ApiError && err.code === 'VERSION_CONFLICT') {
        setConflictOpen(true);
      }
    },
  });

  const update = (patch: Partial<Omit<typeof current, 'key'>>) => {
    setDraft({ ...current, ...patch });
  };

  return (
    <Drawer
      open={customerId !== null}
      title={`${text.title}: ${customerName}`}
      size="large"
      onClose={onClose}
    >
      <FieldErrorsAlert problem={save.error instanceof ApiError ? save.error.problem : null} />
      <Typography.Paragraph type="secondary">{text.help}</Typography.Paragraph>
      <Form layout="vertical">
        <Form.Item label={text.emailEnabled}>
          <Switch
            aria-label={text.emailEnabled}
            checked={current.emailEnabled}
            onChange={(v) => {
              update({ emailEnabled: v });
            }}
          />
        </Form.Item>
        <Form.Item
          label={text.emails}
          validateStatus={invalid ? 'error' : ''}
          help={invalid ? text.invalid : text.emailsHelp}
        >
          <Select
            aria-label={text.emails}
            mode="tags"
            open={false}
            tokenSeparators={[',', ';', ' ']}
            value={current.emails}
            onChange={(v: string[]) => {
              update({ emails: v });
            }}
          />
        </Form.Item>
        <Form.Item label={text.events}>
          <Checkbox.Group
            value={current.events}
            onChange={(v) => {
              update({ events: v.map(String) });
            }}
            options={EVENTS.map((e) => ({ value: e, label: text.eventLabels[e] }))}
          />
        </Form.Item>
      </Form>
      <Can permission="masterdata.write">
        <Space>
          <Button
            type="primary"
            loading={save.isPending}
            disabled={query.isLoading}
            onClick={() => {
              save.mutate();
            }}
          >
            {MASTERDATA_VI.common.save}
          </Button>
        </Space>
      </Can>
      <VersionConflictModal
        open={conflictOpen}
        onCancel={() => {
          setConflictOpen(false);
        }}
        onReload={() => {
          setConflictOpen(false);
          setDraft(null);
          void qc.invalidateQueries({ queryKey: ['customer-notification-settings', customerId] });
        }}
      />
    </Drawer>
  );
}
