import { render, screen } from '@testing-library/react';
import { describe, expect, it } from 'vitest';
import { App } from './App';
import { vi as text } from './vi';

describe('App (driver)', () => {
  it('hiện tiêu đề tiếng Việt lấy từ vi.ts', () => {
    render(<App />);
    expect(screen.getByRole('heading', { name: text.title })).toBeInTheDocument();
  });
});
