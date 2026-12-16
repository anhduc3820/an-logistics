import { cleanup, render, screen } from '@testing-library/react';
import { afterEach, describe, expect, it } from 'vitest';
import { KpiCards, percentText } from './KpiCards';
import { type KpiReport } from './reportsApi';
import { REPORTS_VI } from './vi';

describe('Thẻ chỉ số khi API trả null (RPT-03)', () => {
  afterEach(cleanup);

  it('không có số liệu thì hiện gạch, không kèm dấu %', () => {
    expect(percentText(null as unknown as undefined)).toBe('—');
    expect(percentText(undefined)).toBe('—');
  });

  it('chỉ số không có mục tiêu thì không hiện chữ Mục tiêu', () => {
    const noTarget = { value: null, targetPercent: null };
    const report = Object.fromEntries(
      Object.keys(REPORTS_VI.kpis).map((key) => [key, noTarget]),
    ) as unknown as KpiReport;

    render(<KpiCards report={report} />);

    expect(screen.queryByText(new RegExp(REPORTS_VI.target))).toBeNull();
    expect(screen.queryByText(/null/)).toBeNull();
  });
});
