import { type DriverTrip, type DriverTripStop, type DriverTripTask } from '../api/driverApi.js';

export function taskFixture(overrides: Partial<DriverTripTask> = {}): DriverTripTask {
  return {
    id: 'task-1',
    orderId: 'order-1',
    type: 'DELIVERY',
    status: 'PENDING',
    requiredPhotos: 2,
    signatureRequired: true,
    documentPhotoRequired: false,
    recipientNameRequired: true,
    paperworkCollectRequired: false,
    palletReturnRequired: false,
    contactName: 'Anh Kho',
    contactPhone: '+84900000001',
    windowFrom: '2026-12-09T01:00:00Z',
    windowTo: '2026-12-09T03:00:00Z',
    completedAt: null,
    recipientName: null,
    ...overrides,
  };
}

export function stopFixture(overrides: Partial<DriverTripStop> = {}): DriverTripStop {
  return {
    id: 'stop-1',
    seq: 1,
    addressText: '12 Đường Thử, Bình Dương',
    lat: 10.9,
    lng: 106.7,
    geofenceRadiusM: 200,
    status: 'PENDING',
    actualSeq: null,
    arrivedAt: null,
    workStartedAt: null,
    departedAt: null,
    handledBy: null,
    tasks: [taskFixture()],
    ...overrides,
  };
}

export function tripFixture(overrides: Partial<DriverTrip> = {}): DriverTrip {
  return {
    id: 'trip-1',
    code: 'CH-2612-0001',
    status: 'DISPATCHED',
    waybillVersion: 1,
    plannedStartAt: '2026-12-09T00:00:00Z',
    plannedEndAt: '2026-12-09T10:00:00Z',
    startedAt: null,
    odometerStartKm: null,
    completedAt: null,
    operator: {
      name: 'Công ty Thử Nghiệm',
      transportLicenseNo: 'GP-000',
      addressText: '1 Đường Mẫu',
      phone: '+84900000000',
    },
    vehiclePlate: '51C-000.01',
    trailerPlate: null,
    driverName: 'Tài xế Thử',
    orders: [
      {
        id: 'order-1',
        code: 'DH-2612-0001',
        customerName: 'Khách Mẫu',
        contractCode: null,
        cargoDescription: 'Thùng carton',
        totalWeightKg: 1250.5,
        totalVolumeM3: null,
        totalPackages: 40,
        items: [],
      },
    ],
    stops: [stopFixture()],
    ...overrides,
  };
}
