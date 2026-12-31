"use client";

import { useId, useState } from "react";
import { Field, OptionSelect } from "@/components/form";
import { SearchList } from "@/components/search-list";
import { Button } from "@/components/ui/button";
import {
  Dialog,
  DialogClose,
  DialogContent,
  DialogDescription,
  DialogFooter,
  DialogHeader,
  DialogTitle,
} from "@/components/ui/dialog";
import { Input } from "@/components/ui/input";
import type { Disease, DiseaseMaster } from "@/fake/types";
import { ALL_RECEIPTS } from "@/fake/screens/patient/combinations";

export type DiseaseInput = Omit<Disease, "id" | "patientId">;

export const NOT_ACCIDENT = { value: "-", label: "事故ではない" };
const NO_MODIFIER = "なし";
const MODIFIERS = [NO_MODIFIER, "右", "左", "両側"];
const SCOPES = ["外来", "入院", "入院・外来"] as const;

type Props = {
  masters: DiseaseMaster[];
  today: string;
  /** 載せるレセプトの選択肢（BR-064） */
  receipts: string[];
  /** 病名にひも付けられる事故（BR-367） */
  accidents: { value: string; label: string }[];
  /** 入外区分の初期値 */
  defaultScope?: Disease["scope"];
  onSave: (disease: DiseaseInput) => void;
};

/** D07 傷病名の入力（UC-029） */
export function DiseaseDialog({
  open,
  onOpenChange,
  ...props
}: Props & { open: boolean; onOpenChange: (open: boolean) => void }) {
  return (
    <Dialog open={open} onOpenChange={onOpenChange}>
      <DialogContent>
        <DialogHeader>
          <DialogTitle>傷病名を追加</DialogTitle>
          <DialogDescription>病名を探して選び、必要なら修飾語を付けます。</DialogDescription>
        </DialogHeader>
        <DiseaseForm {...props} />
      </DialogContent>
    </Dialog>
  );
}

function DiseaseForm({ masters, today, receipts, accidents, defaultScope = "外来", onSave }: Props) {
  const id = useId();
  const [master, setMaster] = useState<DiseaseMaster>();
  const [modifier, setModifier] = useState(NO_MODIFIER);
  const [isMain, setIsMain] = useState(false);
  const [isSuspected, setIsSuspected] = useState(false);
  const [scope, setScope] = useState<Disease["scope"]>(defaultScope);
  const [startDate, setStartDate] = useState(today);
  const [receipt, setReceipt] = useState(ALL_RECEIPTS);
  const [accidentId, setAccidentId] = useState(NOT_ACCIDENT.value);
  const [errors, setErrors] = useState<{ master?: string; startDate?: string }>({});

  const displayName =
    master && `${modifier === NO_MODIFIER ? "" : modifier}${master.name}${isSuspected ? "の疑い" : ""}`;

  function save(event: React.FormEvent) {
    event.preventDefault();
    const next = {
      master: master ? undefined : "病名を選んでください。",
      startDate: startDate ? undefined : "開始日を入れてください。",
    };
    setErrors(next);
    if (!master || !displayName || !startDate) return;
    onSave({
      displayName,
      icd10: master.icd10,
      isMain,
      isSuspected,
      scope,
      startDate,
      receipt: receipt === ALL_RECEIPTS ? undefined : receipt,
      accidentId: accidentId === NOT_ACCIDENT.value ? undefined : accidentId,
    });
  }

  return (
    <form onSubmit={save} noValidate className="flex flex-col gap-4">
      <Field id={`${id}-name`} label="病名" error={errors.master}>
        {master ? (
          <div className="flex items-center rounded-lg bg-row-selected py-2 pr-2 pl-3.5">
            <span className="mr-3 text-[0.9375rem] font-bold">{displayName}</span>
            <span className="text-xs text-muted-foreground">ICD-10 {master.icd10}</span>
            <Button variant="ghost" size="xs" className="ml-auto text-info" onClick={() => setMaster(undefined)}>
              選び直す
            </Button>
          </div>
        ) : (
          <SearchList
            id={`${id}-name`}
            label="病名"
            items={masters}
            fields={(m) => [m.name, m.icd10]}
            itemKey={(m) => m.name}
            placeholder="病名か ICD-10 で探す"
            invalid={!!errors.master}
            onSelect={setMaster}
          >
            {(m) => (
              <>
                <span className="font-bold">{m.name}</span>
                <span className="text-xs text-muted-foreground">{m.icd10}</span>
              </>
            )}
          </SearchList>
        )}
      </Field>

      <div className="grid grid-cols-3 gap-4">
        <Field id={`${id}-modifier`} label="修飾語">
          <OptionSelect
            id={`${id}-modifier`}
            value={modifier}
            options={MODIFIERS}
            onChange={(value) => setModifier(value ?? NO_MODIFIER)}
          />
        </Field>
        <Field id={`${id}-scope`} label="入外区分">
          <OptionSelect
            id={`${id}-scope`}
            value={scope}
            options={SCOPES}
            onChange={(value) => setScope((value as Disease["scope"]) ?? "外来")}
          />
        </Field>
        <Field id={`${id}-start`} label="開始日" error={errors.startDate}>
          <Input
            id={`${id}-start`}
            type="date"
            value={startDate}
            aria-invalid={!!errors.startDate}
            onChange={(event) => setStartDate(event.target.value)}
          />
        </Field>
      </div>

      <div className="grid grid-cols-3 items-end gap-4">
        <Field id={`${id}-receipt`} label="載せるレセプト" className="col-span-2">
          <OptionSelect
            id={`${id}-receipt`}
            value={receipt}
            options={receipts}
            onChange={(value) => setReceipt(value ?? ALL_RECEIPTS)}
          />
        </Field>
        {accidents.length > 0 && (
          <Field id={`${id}-accident`} label="原因の事故">
            <OptionSelect
              id={`${id}-accident`}
              value={accidentId}
              options={[NOT_ACCIDENT, ...accidents]}
              onChange={(value) => setAccidentId(value ?? NOT_ACCIDENT.value)}
            />
          </Field>
        )}
      </div>

      <div className="flex gap-6">
        <CheckField label="主病" checked={isMain} onChange={setIsMain} />
        <CheckField label="疑い" checked={isSuspected} onChange={setIsSuspected} />
      </div>

      <DialogFooter>
        <DialogClose render={<Button variant="secondary" />}>やめる</DialogClose>
        <Button type="submit">保存</Button>
      </DialogFooter>
    </form>
  );
}

function CheckField({
  label,
  checked,
  onChange,
}: {
  label: string;
  checked: boolean;
  onChange: (checked: boolean) => void;
}) {
  return (
    <label className="flex items-center gap-2">
      <input
        type="checkbox"
        className="size-4.5 accent-primary"
        checked={checked}
        onChange={(event) => onChange(event.target.checked)}
      />
      {label}
    </label>
  );
}
