import { describe, expect, it } from 'vitest';
import { PlateBadge } from './PlateBadge.js';
import { RouteProgress } from './RouteProgress.js';

describe('thành phần nhận diện', () => {
  it('không có điểm dừng thì không vẽ trục', () => {
    expect(RouteProgress({ done: 0, total: 0, label: 'x' })).toBeNull();
  });

  it('không có biển số thì hiện dấu gạch', () => {
    expect(PlateBadge({ plate: null })).toMatchObject({ props: { children: '—' } });
    expect(PlateBadge({ plate: '51C-000.01' })).toMatchObject({
      props: { className: 'tms-plate' },
    });
  });
});
