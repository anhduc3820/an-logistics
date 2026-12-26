import { SafetyOutlined } from '@ant-design/icons';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { ApiError, type components, unwrapResponse } from '@tms/api-client';
import { Can, VersionConflictModal } from '@tms/ui';
import {
  App as AntdApp,
  Button,
  Card,
  Checkbox,
  Col,
  Divider,
  Row,
  Space,
  Spin,
  Tag,
  Typography,
} from 'antd';
import { useState } from 'react';
import { api } from '../../lib/api';
import { LoadErrorAlert } from '../../lib/LoadErrorAlert';
import { PLATFORM_VI } from './vi';
import { PageTitle } from '../../lib/PageTitle';
import { saveErrorText, SaveErrorAlert } from '../../lib/SaveErrorAlert';

type RoleView = components['schemas']['RoleView'];

const PERMISSION_GROUPS: readonly { readonly title: string; readonly codes: readonly string[] }[] =
  [
    {
      title: PLATFORM_VI.roles.permissionGroups.platform,
      codes: [
        'user.manage',
        'settings.manage',
        'audit.read',
        'audit.read.settlement',
        'sos.escalation',
      ],
    },
    {
      title: PLATFORM_VI.roles.permissionGroups.masterdata,
      codes: ['masterdata.read', 'masterdata.write', 'contract.write', 'carrier.write'],
    },
    {
      title: PLATFORM_VI.roles.permissionGroups.fleet,
      codes: ['fleet.read', 'fleet.write', 'fleet.status'],
    },
    {
      title: PLATFORM_VI.roles.permissionGroups.operations,
      codes: [
        'order.read',
        'order.write',
        'trip.read',
        'trip.dispatch',
        'trip.backfill',
        'trip.edit_completed',
        'edit.approve',
        'workitem.handle',
        'map.view',
      ],
    },
    {
      title: PLATFORM_VI.roles.permissionGroups.settlement,
      codes: [
        'paperwork.read',
        'paperwork.office',
        'statement.read',
        'statement.export',
        'statement.manage',
        'period.close',
        'period.reopen.request',
        'period.reopen.approve',
        'report.read',
        'report.export',
      ],
    },
    {
      title: PLATFORM_VI.roles.permissionGroups.driver,
      codes: ['driver.self'],
    },
  ];

export function RolesPage() {
  const qc = useQueryClient();
  const { message } = AntdApp.useApp();
  const [selectedRole, setSelectedRole] = useState<RoleView | null>(null);
  const [editedChecked, setEditedChecked] = useState<string[] | null>(null);
  const [conflictOpen, setConflictOpen] = useState(false);

  const rolesQuery = useQuery({
    queryKey: ['roles'],
    queryFn: async () => unwrapResponse(await api.GET('/api/v1/roles')),
  });

  const permsQuery = useQuery({
    queryKey: ['role-permissions', selectedRole?.id],
    enabled: Boolean(selectedRole?.id),
    queryFn: async () =>
      unwrapResponse(
        await api.GET('/api/v1/roles/{id}/permissions', {
          params: { path: { id: selectedRole?.id ?? '' } },
        }),
      ),
  });

  const effectiveChecked = editedChecked ?? permsQuery.data?.permissions ?? [];

  const saveMutation = useMutation({
    mutationFn: async () => {
      unwrapResponse(
        await api.PUT('/api/v1/roles/{id}/permissions', {
          params: { path: { id: selectedRole?.id ?? '' } },
          body: {
            permissions: effectiveChecked,
            version: permsQuery.data?.version ?? selectedRole?.version ?? 0,
          },
        }),
      );
    },
    onSuccess: async () => {
      void message.success(PLATFORM_VI.roles.permissionsSaved);
      setEditedChecked(null);
      await qc.invalidateQueries({ queryKey: ['role-permissions', selectedRole?.id] });
      await qc.invalidateQueries({ queryKey: ['roles'] });
    },
    onError: (err) => {
      if (err instanceof ApiError && err.code === 'VERSION_CONFLICT') {
        setConflictOpen(true);
      }
    },
  });

  const archiveMutation = useMutation({
    mutationFn: async (role: RoleView) => {
      unwrapResponse(
        await api.POST('/api/v1/roles/{id}/archive', {
          params: { path: { id: role.id ?? '' } },
          body: { version: role.version ?? 0 },
        }),
      );
    },
    onSuccess: async () => {
      void message.success(PLATFORM_VI.roles.archivedSuccess);
      setSelectedRole(null);
      setEditedChecked(null);
      await qc.invalidateQueries({ queryKey: ['roles'] });
    },
    onError: (err) => {
      void message.error(saveErrorText(err));
    },
  });

  return (
    <Row gutter={16}>
      <Col xs={24} md={8}>
        <Card title={<PageTitle icon={<SafetyOutlined />}>{PLATFORM_VI.roles.title}</PageTitle>}>
          <LoadErrorAlert queries={[rolesQuery, permsQuery]} />
          {rolesQuery.isLoading ? (
            <Spin />
          ) : (
            <div style={{ display: 'flex', flexDirection: 'column', gap: 6 }}>
              {(rolesQuery.data ?? []).map((role) => {
                const active = selectedRole?.id === role.id;
                return (
                  <div
                    key={role.id ?? role.code ?? ''}
                    role="button"
                    tabIndex={0}
                    style={{
                      cursor: 'pointer',
                      padding: '10px 12px',
                      borderRadius: 6,
                      border: active ? '1px solid #91caff' : '1px solid var(--tms-line)',
                      background: active ? '#e6f4ff' : undefined,
                    }}
                    onClick={() => {
                      saveMutation.reset();
                      setEditedChecked(null);
                      setSelectedRole(role);
                    }}
                    onKeyDown={(e) => {
                      if (e.key === 'Enter' || e.key === ' ') {
                        e.preventDefault();
                        saveMutation.reset();
                        setEditedChecked(null);
                        setSelectedRole(role);
                      }
                    }}
                  >
                    <Space orientation="vertical" size={2} style={{ width: '100%' }}>
                      <Space wrap>
                        <Typography.Text strong>{role.name}</Typography.Text>
                        <Tag>{role.code}</Tag>
                        <Tag color={role.isSystem ? 'blue' : 'purple'}>
                          {role.isSystem
                            ? PLATFORM_VI.roles.systemRole
                            : PLATFORM_VI.roles.customRole}
                        </Tag>
                      </Space>
                      {role.archivedAt && <Tag color="default">{PLATFORM_VI.common.archived}</Tag>}
                    </Space>
                  </div>
                );
              })}
            </div>
          )}
        </Card>
      </Col>

      <Col xs={24} md={16}>
        <Card
          title={
            selectedRole
              ? `${selectedRole.name ?? ''} (${selectedRole.code ?? ''})`
              : PLATFORM_VI.roles.title
          }
          extra={
            selectedRole && (
              <Can permission="user.manage">
                <Space>
                  {!selectedRole.isSystem && !selectedRole.archivedAt && (
                    <Button
                      danger
                      loading={archiveMutation.isPending}
                      onClick={() => {
                        archiveMutation.mutate(selectedRole);
                      }}
                    >
                      {PLATFORM_VI.roles.archiveRole}
                    </Button>
                  )}
                  <Button
                    type="primary"
                    loading={saveMutation.isPending}
                    onClick={() => {
                      saveMutation.mutate();
                    }}
                  >
                    {PLATFORM_VI.roles.savePermissions}
                  </Button>
                </Space>
              </Can>
            )
          }
        >
          {!selectedRole ? (
            <Typography.Text type="secondary">{PLATFORM_VI.roles.selectRoleHint}</Typography.Text>
          ) : (
            <>
              <SaveErrorAlert error={saveMutation.error} />
              <Checkbox.Group
                value={effectiveChecked}
                style={{ width: '100%' }}
                onChange={(vals) => {
                  setEditedChecked(vals.map(String));
                }}
              >
                {PERMISSION_GROUPS.map((group) => (
                  <div key={group.title} style={{ marginBottom: 16 }}>
                    <Divider titlePlacement="left" style={{ margin: '8px 0' }}>
                      {group.title}
                    </Divider>
                    <Row gutter={[12, 10]}>
                      {group.codes.map((code) => (
                        <Col xs={24} sm={12} key={code}>
                          <Checkbox value={code}>
                            <span>{PLATFORM_VI.roles.permissions[code] ?? code}</span>{' '}
                            <Typography.Text type="secondary" style={{ fontSize: 12 }}>
                              ({code})
                            </Typography.Text>
                          </Checkbox>
                        </Col>
                      ))}
                    </Row>
                  </div>
                ))}
              </Checkbox.Group>
            </>
          )}
        </Card>
      </Col>

      <VersionConflictModal
        open={conflictOpen}
        onCancel={() => {
          setConflictOpen(false);
        }}
        onReload={() => {
          setConflictOpen(false);
          setEditedChecked(null);
          void qc.invalidateQueries({ queryKey: ['role-permissions', selectedRole?.id] });
        }}
      />
    </Row>
  );
}
