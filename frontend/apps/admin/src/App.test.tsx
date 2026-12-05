import { cleanup, render, screen } from '@testing-library/react';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { App } from './App';
import { AUTH_VI } from './features/auth/vi';

afterEach(() => {
  cleanup();
  vi.restoreAllMocks();
});

describe('admin App', () => {
  it('redirects unauthenticated users to the Vietnamese login screen', async () => {
    vi.spyOn(globalThis, 'fetch').mockResolvedValue(
      new Response(JSON.stringify({ status: 401, code: 'UNAUTHENTICATED' }), {
        status: 401,
        headers: { 'Content-Type': 'application/problem+json' },
      }),
    );

    render(<App />);
    expect(await screen.findByRole('button', { name: AUTH_VI.loginButton })).toBeInTheDocument();
  });
});
