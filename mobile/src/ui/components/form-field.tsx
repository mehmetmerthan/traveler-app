import { Controller, type Control, type FieldPath, type FieldValues } from 'react-hook-form';
import { useTranslation } from 'react-i18next';

import { TextField, type TextFieldProps } from './text-field';

export type FormFieldProps<TValues extends FieldValues> = Omit<
  TextFieldProps,
  'value' | 'onChangeText' | 'onBlur' | 'error'
> & {
  control: Control<TValues>;
  name: FieldPath<TValues>;
  /** Runs after the value changed, with the new text (for example to revalidate a related field). */
  onChangeValue?: (text: string) => void;
  /** Transforms typed or pasted text before it is stored (for example digits only). */
  sanitize?: (text: string) => string;
};

/**
 * `TextField` bound to a React Hook Form field. Error messages in the form state are i18n keys
 * (client validation) and are translated here, so a form never shows a raw key.
 */
export function FormField<TValues extends FieldValues>({
  control,
  name,
  onChangeValue,
  sanitize,
  ...rest
}: FormFieldProps<TValues>) {
  const { t } = useTranslation();
  return (
    <Controller
      control={control}
      name={name}
      render={({ field, fieldState }) => (
        <TextField
          {...rest}
          value={typeof field.value === 'string' ? field.value : ''}
          onChangeText={(text) => {
            const next = sanitize ? sanitize(text) : text;
            field.onChange(next);
            onChangeValue?.(next);
          }}
          onBlur={field.onBlur}
          error={fieldState.error?.message ? t(fieldState.error.message) : undefined}
        />
      )}
    />
  );
}
