import { Form, Input, InputNumber, Select } from 'antd';
import { type Control, Controller, type FieldPath } from 'react-hook-form';
import { type OrderFormValues, parseVietnamNumber } from './orderForm';

export const options = (labels: Readonly<Record<string, string>>) =>
  Object.entries(labels).map(([value, label]) => ({ value, label }));

interface FieldProps {
  readonly control: Control<OrderFormValues>;
  readonly name: FieldPath<OrderFormValues>;
  readonly label: string;
  readonly disabled?: boolean;
}

export function TextField({
  control,
  name,
  label,
  disabled = false,
  type = 'text',
}: FieldProps & { readonly type?: string }) {
  return (
    <Controller
      control={control}
      name={name}
      render={({ field, fieldState }) => (
        <Form.Item
          label={label}
          htmlFor={name}
          validateStatus={fieldState.error ? 'error' : ''}
          help={fieldState.error?.message}
        >
          <Input
            id={name}
            type={type}
            disabled={disabled}
            value={typeof field.value === 'string' ? field.value : ''}
            onChange={field.onChange}
            onBlur={field.onBlur}
          />
        </Form.Item>
      )}
    />
  );
}

export function NumberField({ control, name, label, disabled = false }: FieldProps) {
  return (
    <Controller
      control={control}
      name={name}
      render={({ field, fieldState }) => (
        <Form.Item
          label={label}
          htmlFor={name}
          validateStatus={fieldState.error ? 'error' : ''}
          help={fieldState.error?.message}
        >
          <InputNumber<number>
            id={name}
            disabled={disabled}
            decimalSeparator=","
            parser={parseVietnamNumber}
            style={{ width: '100%' }}
            value={typeof field.value === 'number' ? field.value : null}
            onChange={(v) => {
              field.onChange(v);
            }}
          />
        </Form.Item>
      )}
    />
  );
}

export function SelectField({
  control,
  name,
  label,
  disabled = false,
  choices,
  onPick,
  required = false,
}: FieldProps & {
  readonly required?: boolean;
  readonly choices: readonly { value: string; label: string }[];
  readonly onPick?: (value: string) => void;
}) {
  return (
    <Controller
      control={control}
      name={name}
      render={({ field, fieldState }) => (
        <Form.Item
          label={label}
          htmlFor={name}
          validateStatus={fieldState.error ? 'error' : ''}
          help={fieldState.error?.message}
        >
          <Select
            id={name}
            allowClear={!required}
            showSearch={{ optionFilterProp: 'label' }}
            disabled={disabled}
            options={[...choices]}
            value={typeof field.value === 'string' && field.value ? field.value : null}
            onChange={(v: string | null | undefined) => {
              field.onChange(v ?? '');
              onPick?.(v ?? '');
            }}
          />
        </Form.Item>
      )}
    />
  );
}
