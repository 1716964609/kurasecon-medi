"use client";

import { useState } from "react";
import type { FormField } from "@/components/form-dialog";
import { Input } from "@/components/ui/input";
import { DiseaseField } from "@/features/diseases/disease-dialog";
import {
  AccountingItemSearch,
  CommentSearch,
  NationalMedicineSearch,
  type FoundItem,
} from "@/features/orders/item-search";
import { idIn } from "@/features/orders/picked-items";
import { graphql } from "@/gql";
import { useData } from "@/lib/query";
import { useNow } from "@/lib/use-now";

// 国のマスターのコードを入れる欄。コードをそのまま入れるか、名前で探して選ぶ

const PROCEDURE_ON = graphql(`
  query ProcedureName($code: String!, $date: Date!) {
    procedureOn(code: $code, date: $date) {
      name
    }
  }
`);

const MEDICINE_ON = graphql(`
  query MedicineName($code: String!, $date: Date!) {
    medicineOn(code: $code, date: $date) {
      name
    }
  }
`);

type FieldProps = Pick<FormField, "name" | "label" | "required" | "when" | "width">;
type InputProps = { id: string; value: string; invalid: boolean; onChange: (value: string) => void };

/** 登録してある番号から引いた名称。「準備中」の版のコードは、コードからは引けないので、これで補う */
type NameOfCode = (code: string) => string | undefined;

/** 診療行為のコード。on は、その日に使える行為から探すとき。省くと今日 */
export const procedureField = ({
  on,
  nameOfCode,
  ...field
}: FieldProps & { on?: string; nameOfCode?: NameOfCode }): FormField => ({
  ...field,
  type: "custom",
  render: (props) => <ProcedureCode {...props} label={field.label} on={on} knownName={nameOfCode?.(props.value)} />,
});

/** 医薬品のコード。自院で採用していない薬も探せる */
export const medicineField = (field: FieldProps): FormField => ({
  ...field,
  type: "custom",
  render: (props) => <MedicineCode {...props} label={field.label} />,
});

/** レセプトの選択式コメントのコード */
export const commentField = ({ nameOfCode, ...field }: FieldProps & { nameOfCode?: NameOfCode }): FormField => ({
  ...field,
  type: "custom",
  render: (props) => <CommentCode {...props} label={field.label} name={nameOfCode?.(props.value)} />,
});

/** 傷病名。値は、コードと名前の JSON */
export const diseaseField = (field: FieldProps): FormField => ({
  ...field,
  type: "custom",
  render: (props) => <DiseaseField {...props} />,
});

function ProcedureCode({
  label,
  on,
  knownName,
  ...props
}: InputProps & { label: string; on: string | undefined; knownName: string | undefined }) {
  const now = useNow();
  const today = on ?? now?.slice(0, 10) ?? "";
  const { value } = props;
  const [picked, setPicked] = useState<FoundItem | null>(null);
  const isReady = value !== "" && today !== "";
  const { data, isFetching } = useData(PROCEDURE_ON, { code: value, date: today }, { enabled: isReady });
  const pickedName = picked && idIn(picked.key, "procedure") === value ? picked.name : undefined;
  const name = data?.procedureOn?.name ?? pickedName ?? knownName ?? null;
  return (
    <CodeInput {...props} label={label} name={isReady && !isFetching ? name : undefined}>
      <AccountingItemSearch
        on={today}
        only="procedure"
        onSelect={(item) => {
          setPicked(item);
          props.onChange(idIn(item.key, "procedure") ?? "");
        }}
      />
    </CodeInput>
  );
}

function MedicineCode({ label, ...props }: InputProps & { label: string }) {
  const today = useNow()?.slice(0, 10) ?? "";
  const { value } = props;
  const isReady = value !== "" && today !== "";
  const { data, isFetching } = useData(MEDICINE_ON, { code: value, date: today }, { enabled: isReady });
  return (
    <CodeInput {...props} label={label} name={isReady && !isFetching ? (data?.medicineOn?.name ?? null) : undefined}>
      <NationalMedicineSearch on={today} onSelect={({ code }) => props.onChange(code)} />
    </CodeInput>
  );
}

function CommentCode({ name, ...props }: InputProps & { label: string; name: string | undefined }) {
  const [picked, setPicked] = useState<{ code: string; text: string } | null>(null);
  return (
    <CodeInput {...props} name={picked?.code === props.value ? picked.text : name}>
      <CommentSearch
        onSelect={(comment) => {
          setPicked(comment);
          props.onChange(comment.code);
        }}
      />
    </CodeInput>
  );
}

function CodeInput({
  id,
  label,
  value,
  invalid,
  name,
  onChange,
  children,
}: InputProps & {
  label: string;
  /** コードに当たる名前。見つからなければ null */
  name: string | null | undefined;
  children: React.ReactNode;
}) {
  return (
    <div className="flex flex-col gap-2">
      <div className="flex items-center gap-3">
        <Input
          id={id}
          aria-label={label}
          aria-invalid={invalid}
          inputMode="numeric"
          placeholder="コード"
          className="w-32 shrink-0"
          value={value}
          onChange={(event) => onChange(event.target.value.trim())}
        />
        <span className={name === null ? "text-muted-foreground" : "truncate font-medium"}>
          {name === null ? "確定した版には、このコードがありません" : name}
        </span>
      </div>
      {children}
    </div>
  );
}
