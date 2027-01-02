"use client";

import { XIcon } from "lucide-react";
import { useId, useState } from "react";
import { Chips } from "@/components/chips";
import { Field, OptionSelect } from "@/components/form";
import { SEPARATOR } from "@/components/form-dialog";
import { CONTINUE, Refusal } from "@/components/refusal";
import { Badge } from "@/components/ui/badge";
import { Slip, SlipPart } from "@/components/slip";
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
import { graphql } from "@/gql";
import type { PrescriptionInput, PrescriptionSettingsQuery } from "@/gql/graphql";
import { useData } from "@/lib/query";
import { useSubmit } from "@/lib/use-submit";
import { MedicineSearch, type Medicine } from "./item-search";
import type { OrderEntry } from "./order-actions";
import { doseLabel } from "./order-summary";
import type { OrderView } from "./order-view";
import { SLIP_NAMES, SlipPatient } from "./order-slip";
import { OtcJudgementField } from "./otc-judgement-field";
import { needsPregnancyAnswer, useOtcCheck, type OtcCheck } from "./otc-similar";
import { PregnancyCheck } from "./pregnancy-check";
import {
  judgementOf,
  newItem,
  prescribableForms,
  toDraft,
  toRps,
  type DraftItem,
  type DraftRp,
} from "./prescription-draft";

const SETTINGS = graphql(`
  query PrescriptionSettings($on: Date!) {
    dosageUsages(on: $on) {
      id
      name
      isAsNeeded
    }
    hospitalSettings {
      medicalInstitution {
        isRefillEnabled
      }
    }
  }
`);

const DEFAULTS = graphql(`
  query PrescriptionDefaults($hospitalizationId: Long!) {
    prescriptionDefaults(hospitalizationId: $hospitalizationId) {
      prescriptionType
      startDate
      days
    }
  }
`);

type Usage = PrescriptionSettingsQuery["dosageUsages"][number];
type Category = "定期" | "臨時" | "退院時";

const NOT_SPECIFIED = "指定なし";
const HOSPITAL_STOCK = "院内の在庫";
const BROUGHT_IN = "持参薬";
const WARD_STOCK = "病棟の配置薬";
const NO_REFILL = "使わない";
const CATEGORIES = ["定期", "臨時", "退院時"] as const;
const SUBSTITUTION_REASONS = ["効能効果", "副作用・相互作用", "ガイドライン", "剤形", "在庫状況等"];

type Props = {
  /** セットに入れる処方では渡さない */
  patientId?: number;
  isInpatient: boolean;
  /** 入院の処方の、区分と日数の初期値を読む */
  hospitalizationId?: number;
  /** 直すときの元の処方 */
  previous?: OrderView;
  /** 複製する元の処方 */
  copyOf?: OrderView;
  today: string;
  isDoctor: boolean;
  /** 薬剤のアレルギーなど、入力の上に出す知らせ */
  note?: React.ReactNode;
  onSave: (entry: OrderEntry<"処方">) => Promise<unknown>;
};

/** D08 オーダーの入力のうち処方（UC-034、UC-035） */
export function PrescriptionDialog({ onClose, ...props }: Props & { onClose: () => void }) {
  const { hospitalizationId, previous, copyOf, today } = props;
  const { data: settings } = useData(SETTINGS, { on: today });
  const needsDefaults = hospitalizationId !== undefined && !previous;
  const defaults = useData(DEFAULTS, { hospitalizationId: hospitalizationId ?? 0 }, { enabled: needsDefaults });

  return (
    <Dialog open onOpenChange={(open) => !open && onClose()}>
      <DialogContent className="flex max-h-[calc(100dvh-4rem)] flex-col sm:max-w-3xl">
        <DialogHeader>
          <DialogTitle>処方を{previous ? "直す" : copyOf ? "複製" : "追加"}</DialogTitle>
          <DialogDescription>一つの Rp には、剤形、用法、日数が同じ薬だけを入れます。</DialogDescription>
        </DialogHeader>
        {settings && (!needsDefaults || !defaults.isPending) && (
          <PrescriptionForm {...props} settings={settings} defaults={defaults.data?.prescriptionDefaults} />
        )}
      </DialogContent>
    </Dialog>
  );
}

function PrescriptionForm({
  patientId,
  isInpatient,
  previous,
  copyOf,
  today,
  isDoctor,
  note,
  settings,
  defaults,
  onSave,
}: Props & {
  settings: PrescriptionSettingsQuery;
  defaults?: { prescriptionType: PrescriptionInput["prescriptionType"]; startDate: string; days: number | null };
}) {
  const id = useId();
  const source = previous ?? copyOf;
  const old = source?.content.__typename === "Prescription" ? source.content.rps : [];
  const [category, setCategory] = useState<Category>(
    ((previous ? old[0]?.rp.prescriptionType : defaults?.prescriptionType) as Category | undefined) ?? "臨時",
  );
  const [date, setDate] = useState(previous?.order.startDate ?? defaults?.startDate ?? today);
  const [refillCount, setRefillCount] = useState(source?.order.refillCount ?? null);
  const [dispensing, setDispensing] = useState(old[0]?.rp.dispensing ?? (isInpatient ? "院内" : "院外"));
  const [rps, setRps] = useState<DraftRp[]>(() => toDraft(old, { keepsJudgements: !!previous }));
  const { isSending, reasons, needsConfirmation, submit, clear } = useSubmit();

  const check = useOtcCheck({
    patientId,
    medicineIds: rps.flatMap((rp) => rp.items.map((item) => item.facilityMedicineId)),
    isInpatient,
    on: date,
  });

  function change(next: DraftRp[]) {
    setRps(next);
    clear();
  }

  function addRp(medicine: Medicine) {
    const [dosageForm] = prescribableForms(medicine);
    change([
      ...rps,
      {
        number: Math.max(0, ...rps.map((rp) => rp.number)) + 1,
        dosageForm,
        // 定期の処方は、次の処方日までの日数を入れておく（UC-034 の手順 2）
        days: dosageForm === "内用" ? defaults?.days : null,
        items: [newItem(medicine)],
      },
    ]);
  }

  function save(event: React.FormEvent) {
    event.preventDefault();
    event.stopPropagation(); // 開いている元の画面のフォームには伝えない
    submit((acceptsWarnings) =>
      onSave({
        kind: "処方",
        input: {
          dispensing,
          prescriptionType: isInpatient ? category : null,
          refillCount: dispensing === "院外" ? refillCount : null,
          rps: toRps(rps, check, isDoctor),
        },
        previous,
        startDate: date,
        summary: rps.flatMap((rp) => rp.items.map(({ name, dose, unit }) => `${name} ${dose}${unit}`)).join(SEPARATOR),
        note: source?.order.note,
        acceptsWarnings,
      }),
    );
  }

  return (
    <form onSubmit={save} noValidate className="flex min-h-0 flex-col gap-4">
      <div className="scroll-sheet -mx-1 flex min-h-0 flex-col gap-4 px-1 pb-3">
        {note}
        {patientId !== undefined && check && needsPregnancyAnswer(check) && (
          <PregnancyCheck patientId={patientId} check={check} />
        )}
        <Slip
          name={SLIP_NAMES.処方}
          head={patientId !== undefined && <SlipPatient patientId={patientId} today={today} />}
        >
          <SlipPart label="渡し方">
            <div className="flex flex-wrap items-end gap-x-6 gap-y-3">
              {isInpatient && <Chips label="処方の区分" options={CATEGORIES} value={category} onChange={setCategory} />}
              <Chips
                label="院内か院外か"
                options={["院外", "院内"] as const}
                value={dispensing}
                onChange={setDispensing}
              />
              {isInpatient && patientId !== undefined && (
                <Field id={`${id}-date`} label="開始日" className="w-44">
                  <Input
                    id={`${id}-date`}
                    type="date"
                    required
                    value={date}
                    onChange={(event) => event.target.value && setDate(event.target.value)}
                  />
                </Field>
              )}
              {settings.hospitalSettings.medicalInstitution.isRefillEnabled &&
                !isInpatient &&
                dispensing === "院外" && (
                  <Field id={`${id}-refill`} label="リフィル" className="w-32">
                    <OptionSelect
                      id={`${id}-refill`}
                      value={refillCount ? String(refillCount) : NO_REFILL}
                      // 最大 3 回まで（BR-084）
                      options={[NO_REFILL, { value: "2", label: "2回" }, { value: "3", label: "3回" }]}
                      onChange={(value) => setRefillCount(value && value !== NO_REFILL ? Number(value) : null)}
                    />
                  </Field>
                )}
            </div>
          </SlipPart>
          {rps.map((rp, index) => (
            <RpFields
              key={rp.number}
              id={`${id}-${rp.number}`}
              order={index + 1}
              rp={rp}
              on={date}
              usages={settings.dosageUsages}
              check={check}
              isDoctor={isDoctor}
              isInpatient={isInpatient}
              onChange={(values) => change(rps.map((r) => (r === rp ? { ...r, ...values } : r)))}
              onRemove={() => change(rps.filter((r) => r !== rp))}
            />
          ))}
          <SlipPart label={<label htmlFor={`${id}-search`}>{rps.length === 0 ? "薬" : "次の Rp"}</label>}>
            <MedicineSearch
              id={`${id}-search`}
              on={date}
              accepts={(medicine) => prescribableForms(medicine).length > 0 && !medicine.facilityMedicine.bloodKind}
              onSelect={addRp}
            />
          </SlipPart>
        </Slip>
      </div>

      <Refusal reasons={reasons} needsConfirmation={needsConfirmation} />
      <DialogFooter>
        <DialogClose render={<Button variant="secondary" />}>やめる</DialogClose>
        <Button type="submit" disabled={isSending || rps.length === 0}>
          {needsConfirmation ? CONTINUE : "保存"}
        </Button>
      </DialogFooter>
    </form>
  );
}

function RpFields({
  id,
  order,
  rp,
  on,
  usages,
  check,
  isDoctor,
  isInpatient,
  onChange,
  onRemove,
}: {
  id: string;
  /** 何番目の Rp か */
  order: number;
  rp: DraftRp;
  on: string;
  usages: Usage[];
  check: OtcCheck | undefined;
  isDoctor: boolean;
  isInpatient: boolean;
  onChange: (values: Partial<DraftRp>) => void;
  onRemove: () => void;
}) {
  const [isAdding, setIsAdding] = useState(false);
  const [showsMore, setShowsMore] = useState(
    !!(rp.intervalDays || rp.dispensingInstruction || rp.excessReason || rp.isExcludedFromPolypharmacy),
  );
  const { dosageForm, items } = rp;
  const isInternal = dosageForm === "内用";

  function changeUsage(value: string | null) {
    const usage = usages.find((u) => String(u.id) === value);
    // 頓用かどうかが変わると、日数と回数の意味も変わる
    const isAsNeeded = usage?.isAsNeeded ?? false;
    onChange({
      dosageUsageId: usage?.id ?? null,
      isAsNeeded,
      days: isAsNeeded ? null : rp.days,
      repeatCount: isAsNeeded ? rp.repeatCount : null,
    });
  }

  return (
    <fieldset className="min-w-0">
      <legend className="sr-only">Rp {order}</legend>
      <SlipPart
        label={<span aria-hidden>Rp {order}</span>}
        note={
          <>
            <p className="text-xs text-muted-foreground">{dosageForm}</p>
            <Button
              variant="ghost"
              size="xs"
              className="mt-1 -ml-2.5 text-muted-foreground"
              aria-label="この Rp を消す"
              onClick={onRemove}
            >
              消す
            </Button>
          </>
        }
      >
        <div className="flex flex-col gap-3">
          {items.map((item, index) => (
            <ItemFields
              key={`${item.facilityMedicineId ?? item.equipmentCode}-${index}`}
              id={`${id}-${index}`}
              item={item}
              label={doseLabel(rp)}
              check={check}
              isDoctor={isDoctor}
              isInpatient={isInpatient}
              onChange={(values) =>
                onChange({ items: items.map((it, i) => (i === index ? { ...it, ...values } : it)) })
              }
              onRemove={items.length > 1 ? () => onChange({ items: items.filter((_, i) => i !== index) }) : undefined}
            />
          ))}

          {isAdding ? (
            <MedicineSearch
              id={`${id}-search`}
              autoFocus
              on={on}
              accepts={(medicine) =>
                prescribableForms(medicine).includes(dosageForm) &&
                !items.some((item) => item.facilityMedicineId === medicine.facilityMedicine.id)
              }
              onSelect={(medicine) => {
                onChange({ items: [...items, newItem(medicine)] });
                setIsAdding(false);
              }}
            />
          ) : (
            <Button variant="ghost" size="sm" className="self-start text-info" onClick={() => setIsAdding(true)}>
              同じ用法の薬を足す
            </Button>
          )}

          <div className="flex flex-wrap items-end gap-3">
            <Field id={`${id}-usage`} label="用法" className="w-48">
              <OptionSelect
                id={`${id}-usage`}
                className="bg-background"
                value={rp.dosageUsageId ? String(rp.dosageUsageId) : null}
                options={usages.map((usage) => ({ value: String(usage.id), label: usage.name }))}
                onChange={changeUsage}
              />
            </Field>
            {isInternal &&
              (rp.isAsNeeded ? (
                <NumberInput
                  label="回数"
                  unit="回分"
                  value={rp.repeatCount}
                  onChange={(repeatCount) => onChange({ repeatCount })}
                />
              ) : (
                <NumberInput label="日数" unit="日分" value={rp.days} onChange={(days) => onChange({ days })} />
              ))}
            {dosageForm === "外用" && (
              <TextInput
                id={`${id}-site`}
                label="部位"
                value={rp.bodySite}
                onChange={(bodySite) => onChange({ bodySite })}
              />
            )}
            <TextInput
              id={`${id}-note`}
              label="補足"
              value={rp.usageNote}
              onChange={(usageNote) => onChange({ usageNote })}
            />
            {!showsMore && (
              <Button variant="ghost" size="sm" className="text-info" onClick={() => setShowsMore(true)}>
                細かい指定
              </Button>
            )}
          </div>
          {showsMore && (
            <div className="flex flex-wrap items-end gap-3">
              <NumberInput
                label="間に空ける日数"
                unit="日おき"
                value={rp.intervalDays}
                onChange={(intervalDays) => onChange({ intervalDays })}
              />
              <Field id={`${id}-instruction`} label="調剤の指示" className="w-32">
                <OptionSelect
                  id={`${id}-instruction`}
                  className="bg-background"
                  value={rp.dispensingInstruction ?? NOT_SPECIFIED}
                  options={[NOT_SPECIFIED, "粉砕", "混合", "溶解", "別包"]}
                  onChange={(value) =>
                    onChange({
                      dispensingInstruction:
                        value === NOT_SPECIFIED ? null : (value as DraftRp["dispensingInstruction"]),
                    })
                  }
                />
              </Field>
              <TextInput
                id={`${id}-excess`}
                label="日数や枚数が上限を超える理由"
                value={rp.excessReason}
                onChange={(excessReason) => onChange({ excessReason })}
              />
              <label className="flex items-center gap-1.5 pb-2 text-xs whitespace-nowrap">
                <input
                  type="checkbox"
                  className="size-4 accent-primary"
                  checked={rp.isExcludedFromPolypharmacy ?? false}
                  onChange={(event) => onChange({ isExcludedFromPolypharmacy: event.target.checked })}
                />
                多剤投与に数えない
              </label>
            </div>
          )}
        </div>
      </SlipPart>
    </fieldset>
  );
}

/** 薬 1 種類の用量と、後発品の指定、コメント */
function ItemFields({
  id,
  item,
  label,
  check,
  isDoctor,
  isInpatient,
  onChange,
  onRemove,
}: {
  id: string;
  item: DraftItem;
  /** 用量が何の量か */
  label: string;
  check: OtcCheck | undefined;
  isDoctor: boolean;
  isInpatient: boolean;
  onChange: (values: Partial<DraftItem>) => void;
  onRemove?: () => void;
}) {
  const { name, unit, isNarcotic } = item;
  const [showsMore, setShowsMore] = useState(!!(item.comment || item.isBroughtIn || item.isWardStock));
  const medicine = check?.medicines.find((m) => m.facilityMedicineId === item.facilityMedicineId);

  return (
    <div className="flex flex-col gap-2 border-b border-dashed border-rule pb-3">
      <div className="flex flex-wrap items-center gap-2.5">
        <span className="flex min-w-32 flex-1 items-center gap-2 font-bold">
          {name}
          {isNarcotic && <Badge variant="problem">麻薬</Badge>}
        </span>
        <NumberInput
          label={`${name}の用量（${label}）`}
          prefix={label}
          unit={unit}
          value={item.dose}
          onChange={(dose) => onChange({ dose: dose === null ? "" : String(dose) })}
        />
        <OptionSelect
          id={`${id}-substitution`}
          label={`${name}の後発品の指定`}
          className="w-32"
          value={item.genericSubstitution ?? NOT_SPECIFIED}
          options={[NOT_SPECIFIED, "変更不可", "患者希望"]}
          onChange={(value) =>
            onChange({
              genericSubstitution: value === NOT_SPECIFIED ? null : (value as DraftItem["genericSubstitution"]),
              noSubstitutionReason: null,
            })
          }
        />
        {!showsMore && (
          <Button variant="ghost" size="xs" className="text-info" onClick={() => setShowsMore(true)}>
            コメント
          </Button>
        )}
        {onRemove && (
          <Button variant="ghost" size="icon-sm" aria-label={`${name}を消す`} onClick={onRemove}>
            <XIcon aria-hidden />
          </Button>
        )}
      </div>
      {item.genericSubstitution === "変更不可" && (
        <div className="flex items-center gap-2.5">
          <span className="text-xs text-muted-foreground">理由</span>
          <OptionSelect
            id={`${id}-reason`}
            label={`${name}を後発品に変えられない理由`}
            className="flex-1"
            value={item.noSubstitutionReason ?? null}
            options={SUBSTITUTION_REASONS}
            onChange={(value) => onChange({ noSubstitutionReason: value as DraftItem["noSubstitutionReason"] })}
          />
        </div>
      )}
      {showsMore && (
        <div className="flex items-center gap-2.5">
          {isInpatient && (
            <OptionSelect
              id={`${id}-source`}
              label={`${name}をどこから使うか`}
              className="w-36"
              value={item.isBroughtIn ? BROUGHT_IN : item.isWardStock ? WARD_STOCK : HOSPITAL_STOCK}
              options={[HOSPITAL_STOCK, BROUGHT_IN, WARD_STOCK]}
              onChange={(value) => onChange({ isBroughtIn: value === BROUGHT_IN, isWardStock: value === WARD_STOCK })}
            />
          )}
          <Input
            aria-label={`${name}のコメント`}
            className="flex-1"
            placeholder="コメント。例：一包化"
            maxLength={200}
            value={item.comment ?? ""}
            onChange={(event) => onChange({ comment: event.target.value })}
          />
          <label className="flex items-center gap-1.5 text-xs whitespace-nowrap">
            <input
              type="checkbox"
              className="size-4 accent-primary"
              checked={item.isCommentPrinted ?? false}
              onChange={(event) => onChange({ isCommentPrinted: event.target.checked })}
            />
            備考欄に印字
          </label>
        </div>
      )}
      {medicine &&
        (check?.automaticReason ? (
          <p className="text-xs text-muted-foreground">特別の料金：― 支払わない（{check.automaticReason}）</p>
        ) : isDoctor ? (
          <OtcJudgementField
            id={`${id}-otc`}
            name={name}
            medicine={medicine}
            answer={check!.pregnancyAnswer}
            value={judgementOf(item, check)}
            onChange={(otcJudgement) => onChange({ otcJudgement })}
          />
        ) : (
          <p className="text-xs text-pending">特別の料金の対象です。処方する医師が、あとで選びます。</p>
        ))}
    </div>
  );
}

function TextInput({
  id,
  label,
  value,
  onChange,
}: {
  id: string;
  label: string;
  value: string | null | undefined;
  onChange: (value: string) => void;
}) {
  return (
    <Field id={id} label={label} className="min-w-44 flex-1">
      <Input
        id={id}
        className="bg-background"
        maxLength={200}
        value={value ?? ""}
        onChange={(event) => onChange(event.target.value)}
      />
    </Field>
  );
}

function NumberInput({
  label,
  prefix,
  unit,
  value,
  onChange,
}: {
  label: string;
  prefix?: string;
  unit: string;
  value: number | string | null | undefined;
  onChange: (value: number | null) => void;
}) {
  return (
    <div className="flex items-center gap-1.5">
      {prefix && <span aria-hidden>{prefix}</span>}
      <Input
        aria-label={label}
        type="number"
        inputMode="decimal"
        min={0}
        step="any"
        className="w-18 bg-muted text-right ring-1 ring-border"
        value={value ?? ""}
        onChange={(event) => onChange(event.target.value === "" ? null : Number(event.target.value))}
      />
      <span className="whitespace-nowrap">{unit}</span>
    </div>
  );
}
