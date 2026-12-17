import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { cleanup, fireEvent, render, screen, waitFor } from '@testing-library/react';
import { TmsThemeProvider } from '@tms/ui';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { AUTH_VI } from '../auth/vi';
import { vehicleFormSchema } from '../fleet/VehiclesPage';
import { contractFormSchema } from './ContractsPage';
import { customerFormSchema } from './CustomersPage';

const mockNavigate = vi.fn();

vi.mock('@tanstack/react-router', async (importOriginal) => {
  const actual = await importOriginal<typeof import('@tanstack/react-router')>();
  return {
    ...actual,
    useNavigate: () => mockNavigate,
  };
});

import { LoginPage, loginSchema } from '../auth/LoginPage';
import { changePasswordSchema } from '../auth/ChangePasswordPage';
import { parseSearch, stringifySearch } from '../../router';

afterEach(() => {
  cleanup();
  vi.restoreAllMocks();
  mockNavigate.mockReset();
});

describe('P06 complex form schemas & flows', () => {
  it('validates customer proof rules matching backend bounds', () => {
    const valid = customerFormSchema.safeParse({
      code: 'KH-01',
      name: 'Công ty Mẫu',
      pickupMinPhotos: 1,
      deliveryMinPhotos: 2,
      signatureRequired: true,
      documentPhotoRequired: false,
      recipientNameRequired: true,
      paperworkRequired: true,
      paperworkReturnRequired: false,
      palletReturnRequired: true,
      noShare: false,
      archived: false,
    });
    expect(valid.success).toBe(true);

    const tooManyPhotos = customerFormSchema.safeParse({
      code: 'KH-01',
      name: 'Công ty Mẫu',
      pickupMinPhotos: 15,
      deliveryMinPhotos: 1,
      signatureRequired: false,
      documentPhotoRequired: false,
      recipientNameRequired: true,
      paperworkRequired: false,
      paperworkReturnRequired: false,
      palletReturnRequired: true,
      noShare: false,
      archived: false,
    });
    expect(tooManyPhotos.success).toBe(false);
  });

  it('validates contract settlement period bounds and vehicle positive weights', () => {
    expect(
      contractFormSchema.safeParse({
        customerId: '00000000-0000-0000-0000-000000000001',
        code: 'HD-2026',
        validFrom: '2026-01-26',
        periodType: 'MONTH',
        periodAnchorDay: 26,
        assignmentRule: 'LAST_DELIVERY_DONE',
        archived: false,
      }).success,
    ).toBe(true);

    expect(
      contractFormSchema.safeParse({
        customerId: '00000000-0000-0000-0000-000000000001',
        code: 'HD-2026',
        validFrom: '2026-01-26',
        periodType: 'MONTH',
        periodAnchorDay: 31, // tối đa 28 theo Đ-14
        assignmentRule: 'LAST_DELIVERY_DONE',
        archived: false,
      }).success,
    ).toBe(false);

    expect(
      vehicleFormSchema.safeParse({
        plate: '51C-123.45',
        vehicleTypeId: '00000000-0000-0000-0000-000000000002',
        ownership: 'OWNED',
        payloadKg: -500,
        archived: false,
      }).success,
    ).toBe(false);
  });

  it('shows validation errors on empty login and redirects to /change-password when mustChangePassword is true', async () => {
    const fetchSpy = vi.spyOn(globalThis, 'fetch').mockResolvedValue(
      new Response(
        JSON.stringify({
          id: '00000000-0000-0000-0000-000000000001',
          fullName: 'Quản trị',
          phone: '+84900000001',
          mustChangePassword: true,
          roles: ['ADMIN'],
          permissions: ['masterdata.read'],
        }),
        { status: 200, headers: { 'Content-Type': 'application/json' } },
      ),
    );

    const qc = new QueryClient();
    render(
      <TmsThemeProvider>
        <QueryClientProvider client={qc}>
          <LoginPage reason="SESSION_REVOKED" />
        </QueryClientProvider>
      </TmsThemeProvider>,
    );

    expect(screen.getByText(AUTH_VI.sessionRevokedBanner)).toBeInTheDocument();

    fireEvent.click(screen.getByRole('button', { name: AUTH_VI.loginButton }));
    expect(await screen.findByText(AUTH_VI.phoneRequired)).toBeInTheDocument();
    expect(fetchSpy).not.toHaveBeenCalled();

    fireEvent.change(screen.getByPlaceholderText(AUTH_VI.phonePlaceholder), {
      target: { value: '+84900000001' },
    });
    fireEvent.change(screen.getByPlaceholderText(AUTH_VI.passwordPlaceholder), {
      target: { value: 'AnLog!2026#Demo' },
    });
    fireEvent.click(screen.getByRole('button', { name: AUTH_VI.loginButton }));

    await waitFor(() => {
      expect(mockNavigate).toHaveBeenCalledWith({ to: '/change-password' });
    });
  });

  it('validates login phone format, empty new password, and clean URL search serialization', () => {
    expect(loginSchema.safeParse({ phone: 'abc', password: 'secret' }).success).toBe(false);
    expect(loginSchema.safeParse({ phone: '0901234567', password: 'secret' }).success).toBe(true);

    const emptyNewPwd = changePasswordSchema.safeParse({
      currentPassword: 'oldpassword',
      newPassword: '',
      confirmPassword: '',
    });
    expect(emptyNewPwd.success).toBe(false);
    expect(emptyNewPwd.error?.issues[0]?.message).toBe(AUTH_VI.newPasswordRequired);

    expect(stringifySearch({ q: '900.01', page: 0 })).toBe('?q=900.01&page=0');
    expect(parseSearch('?q=900.01&page=0')).toEqual({ q: '900.01', page: '0' });
  });
});
