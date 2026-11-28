import { TextField, type TextFieldProps } from './text-field';

export type TextAreaProps = Omit<TextFieldProps, 'multiline' | 'secure'> & {
  /** Maximum characters. Always supplied by the caller (it comes from the API), never fixed here. */
  limit?: number;
};

/** Multiline text input with an optional "count / limit" counter. */
export function TextArea({ limit, minLines = 4, ...rest }: TextAreaProps) {
  return <TextField {...rest} multiline minLines={minLines} counterLimit={limit} />;
}
