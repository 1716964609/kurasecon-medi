"use client";

import { useId } from "react";
import { Field } from "@/components/form";
import { Input } from "@/components/ui/input";

/** 名前の付いた 1 行の入力欄 */
export function TextField({
  label,
  value,
  onChange,
  ...props
}: Omit<React.ComponentProps<typeof Input>, "value" | "onChange" | "id"> & {
  label: string;
  value: string;
  onChange: (value: string) => void;
}) {
  const id = useId();
  return (
    <Field id={id} label={label}>
      <Input id={id} value={value} onChange={(event) => onChange(event.target.value)} {...props} />
    </Field>
  );
}
