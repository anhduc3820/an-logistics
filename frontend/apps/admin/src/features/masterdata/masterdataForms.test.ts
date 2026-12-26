import { describe, expect, it } from 'vitest';
import { customerFormSchema } from './CustomersPage';

const customer = {
  code: 'QA',
  name: 'Khách thử',
  pickupMinPhotos: 0,
  deliveryMinPhotos: 1,
  signatureRequired: false,
  documentPhotoRequired: false,
  recipientNameRequired: true,
  paperworkRequired: false,
  paperworkReturnRequired: false,
  palletReturnRequired: false,
  noShare: false,
  archived: false,
};

describe('BUG-009 email liên hệ của khách hàng', () => {
  it.each([undefined, '', ' kho@example.vn '])('nhận %j', (contactEmail) => {
    expect(customerFormSchema.safeParse({ ...customer, contactEmail }).success).toBe(true);
  });

  it.each(['khong-phai-email', 'a@b', 'a@example.vn,b@example.vn'])(
    'từ chối %j',
    (contactEmail) => {
      expect(customerFormSchema.safeParse({ ...customer, contactEmail }).success).toBe(false);
    },
  );
});
