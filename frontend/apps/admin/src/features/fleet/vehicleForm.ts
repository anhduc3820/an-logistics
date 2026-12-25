import type { components } from '@tms/api-client';
import { z } from 'zod';
import { FLEET_VI } from './vi';

type VehicleDto = components['schemas']['VehicleDto'];

export const vehicleFormSchema = z.object({
  plate: z.string().trim().min(1, FLEET_VI.vehicles.plateRequired).max(30),
  vehicleTypeId: z.string().min(1, FLEET_VI.vehicles.vehicleTypeRequired),
  ownership: z.enum(['OWNED', 'LEASED']),
  payloadKg: z.number().positive().optional(),
  grossWeightKg: z.number().positive().optional(),
  defaultDriverId: z.string().optional(),
  archived: z.boolean(),
});

export type VehicleFormValues = z.infer<typeof vehicleFormSchema>;

export function toVehicleFormValues(row: VehicleDto): VehicleFormValues {
  return {
    plate: row.plate ?? '',
    vehicleTypeId: row.vehicleTypeId ?? '',
    ownership: row.ownership === 'LEASED' ? 'LEASED' : 'OWNED',
    ...(typeof row.payloadKg === 'number' ? { payloadKg: row.payloadKg } : {}),
    ...(typeof row.grossWeightKg === 'number' ? { grossWeightKg: row.grossWeightKg } : {}),
    ...(row.defaultDriverId ? { defaultDriverId: row.defaultDriverId } : {}),
    archived: Boolean(row.archivedAt),
  };
}

export function toVehicleBody(values: VehicleFormValues) {
  return {
    plate: values.plate,
    vehicleTypeId: values.vehicleTypeId,
    ownership: values.ownership,
    ...(values.payloadKg !== undefined ? { payloadKg: values.payloadKg } : {}),
    ...(values.grossWeightKg !== undefined ? { grossWeightKg: values.grossWeightKg } : {}),
    ...(values.defaultDriverId ? { defaultDriverId: values.defaultDriverId } : {}),
  };
}
