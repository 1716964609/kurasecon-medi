"use client";

import { XIcon } from "lucide-react";
import { useId, useState } from "react";
import { Chips } from "@/components/chips";
import { Field, OptionSelect } from "@/components/form";
import { SearchList } from "@/components/search-list";
import { Badge } from "@/components/ui/badge";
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
import {
  PRESCRIPTION_CATEGORIES,
  type DosageUsage,
  type Medicine,
  type Prescription,
  type Rp,
  type RpItem,
} from "@/fake/types";
import { formatDate } from "@/lib/format";
import { OtcJudgementField } from "./otc-judgement-field";
import { PregnancyCheck, usePregnancyAnswers } from "./pregnancy-check";
import {
  doseLabel,
  initialOtcJudgement,
  needsOtcJudgement,
  needsPregnancyAnswer,
  validateRp,
  type Situation,
} from "./prescription";

/** 薬の検索に要る文字数（BR-081） */
const MIN_KEYWORD = 3;
const NOT_SPECIFIED = "指定なし";
const SUBSTITUTIONS = [NOT_SPECIFIED, "変更不可", "患者希望"];
/** 「変更不可」の理由。見本の文 */
const SUBSTITUTION_REASONS = [
  "後発品で副作用が出たことがある",
  "形や大きさが違い、飲みにくい",
  "後発品の在庫が足りない",
  "治療の経過から、変えないほうがよい",
];
const HOSPITAL_STOCK = "院内の在庫";
const SOURCES = [HOSPITAL_STOCK, "持参薬", "病棟配置薬"];
const NO_REFILL = "使わない";
/** 最大 3 回まで（BR-084） */
const REFILL_COUNTS = [NO_REFILL, "2回", "3回"];

type Props = {
  /** 直すときの元の処方 */
  prescription?: Prescription;
  /** 直すときと写すときの、元の開始日 */
  startDate?: string;
  situation: Situation;
  medicines: Medicine[];
  usages: DosageUsage[];
  /** 薬剤のアレルギーなど、入力の上に出す知らせ */
  note?: React.ReactNode;
  onSave: (prescription: Prescription, startDate: string) => void;
};

/** D08 オーダーの入力のうち処方（UC-034、UC-035） */
export function PrescriptionDialog({
  open,
  onOpenChange,
  title,
  ...props
}: Props & { open: boolean; onOpenChange: (open: boolean) => void; title: string }) {
  return (
    <Dialog open={open} onOpenChange={onOpenChange}>
      <DialogContent className="flex max-h-[calc(100dvh-4rem)] flex-col sm:max-w-3xl">
        <DialogHeader>
          <DialogTitle>{title}</DialogTitle>
          <DialogDescription>一つの Rp には、剤形、用法、日数が同じ薬だけを入れます。</DialogDescription>
        </DialogHeader>
        <PrescriptionForm {...props} />
      </DialogContent>
    </Dialog>
  );
}

function PrescriptionForm({ prescription, startDate, situation, medicines, usages, note, onSave }: Props) {
  const id = useId();
  const { isInpatient, regular } = situation;
  const { today: pregnancyAnswer } = usePregnancyAnswers(situation.patient?.id);
  const errorsOf = (rp: Rp) => validateRp(rp, { ...situation, pregnancyAnswer });
  // 締切の前なら定期、過ぎていれば臨時から始める（BR-082）
  const [category, setCategory] = useState<Prescription["category"]>(
    isInpatient ? (prescription?.category ?? (regular?.dates.length ? "定期" : "臨時")) : undefined,
  );
  const [date, setDate] = useState(startDate ?? (category === "定期" ? regular!.dates[0] : situation.on));
  const [refillCount, setRefillCount] = useState(prescription?.refillCount);
  const [dispensing, setDispensing] = useState(prescription?.dispensing ?? (isInpatient ? "院内" : "院外"));
  const [rps, setRps] = useState<Rp[]>(prescription?.rps ?? []);
  // エラーは保存を押したときにまとめて出し、押したあとは直すたびに消えていく（NFR-031）
  const [showsErrors, setShowsErrors] = useState(false);

  const newItem = (medicine: Medicine): RpItem => ({
    medicine,
    dose: medicine.defaultDose,
    otcJudgement: initialOtcJudgement(medicine, situation),
  });
  const changeRp = (index: number, values: Partial<Rp>) =>
    setRps(rps.map((rp, i) => (i === index ? { ...rp, ...values } : rp)));

  function save(event: React.FormEvent) {
    event.preventDefault();
    setShowsErrors(true);
    if (rps.length === 0 || !date || rps.some((rp) => errorsOf(rp).length > 0)) return;
    onSave(
      { kind: "処方", dispensing, category, refillCount: dispensing === "院外" ? refillCount : undefined, rps },
      date,
    );
  }

  function changeCategory(next: NonNullable<Prescription["category"]>) {
    setCategory(next);
    if (next === "定期" && !regular?.dates.includes(date)) setDate(regular?.dates[0] ?? "");
  }

  return (
    <form onSubmit={save} noValidate className="flex min-h-0 flex-col gap-4">
      <div className="flex flex-wrap items-end gap-x-6 gap-y-3">
        {category && (
          <Chips
            label="処方の区分"
            // 締切を決めていない病棟では、定期を選べない
            options={PRESCRIPTION_CATEGORIES.filter((c) => c !== "定期" || regular?.dates.length)}
            value={category}
            onChange={changeCategory}
          />
        )}
        <Chips label="院内か院外か" options={["院外", "院内"] as const} value={dispensing} onChange={setDispensing} />
        {isInpatient && (
          <Field
            id={`${id}-date`}
            label={category === "定期" ? "開始日（定期の処方日）" : "開始日"}
            error={showsErrors && !date ? "開始日を入れてください。" : undefined}
            className="w-52"
          >
            {category === "定期" ? (
              <OptionSelect
                id={`${id}-date`}
                value={date ? formatDate(date) : null}
                options={regular!.dates.map(formatDate)}
                onChange={(value) => setDate(regular!.dates.find((d) => formatDate(d) === value) ?? "")}
              />
            ) : (
              <Input id={`${id}-date`} type="date" value={date} onChange={(event) => setDate(event.target.value)} />
            )}
          </Field>
        )}
        {situation.usesRefill && dispensing === "院外" && (
          <Field id={`${id}-refill`} label="リフィル" className="w-32">
            <OptionSelect
              id={`${id}-refill`}
              value={refillCount ? `${refillCount}回` : NO_REFILL}
              options={REFILL_COUNTS}
              onChange={(value) => setRefillCount(value && value !== NO_REFILL ? Number(value[0]) : undefined)}
            />
          </Field>
        )}
      </div>
      {note}
      {!isInpatient &&
        needsPregnancyAnswer(
          rps.flatMap((rp) => rp.items.map((item) => item.medicine)),
          situation.patient,
          situation.on,
        ) && <PregnancyCheck patientId={situation.patient!.id} />}
      <div className="-mx-1 flex min-h-0 flex-1 flex-col gap-3 overflow-y-auto px-1 pb-1">
        {rps.map((rp, index) => (
          <RpFields
            key={index}
            id={`${id}-${index}`}
            number={index + 1}
            rp={rp}
            medicines={medicines}
            usages={usages}
            situation={situation}
            errors={showsErrors ? errorsOf(rp) : []}
            onChange={(values) => changeRp(index, values)}
            onAddMedicine={(medicine) => changeRp(index, { items: [...rp.items, newItem(medicine)] })}
            onRemove={() => setRps(rps.filter((_, i) => i !== index))}
          />
        ))}
        <Field
          id={`${id}-search`}
          label={rps.length === 0 ? "薬" : "別の Rp に薬を足す"}
          error={showsErrors && rps.length === 0 ? "薬を 1 種類以上選んでください。" : undefined}
        >
          <MedicineSearch
            id={`${id}-search`}
            medicines={medicines}
            onSelect={(medicine) =>
              setRps([
                ...rps,
                {
                  items: [newItem(medicine)],
                  // 定期の処方は、次の処方日までの日数を入れておく（UC-034 の手順 2）
                  days: category === "定期" && medicine.dosageForm === "内用" ? regular?.cycle : undefined,
                },
              ])
            }
          />
        </Field>
      </div>

      <DialogFooter>
        <DialogClose render={<Button variant="secondary" />}>やめる</DialogClose>
        <Button type="submit">保存</Button>
      </DialogFooter>
    </form>
  );
}

function RpFields({
  id,
  number,
  rp,
  medicines,
  usages,
  situation,
  errors,
  onChange,
  onAddMedicine,
  onRemove,
}: {
  id: string;
  number: number;
  rp: Rp;
  medicines: Medicine[];
  usages: DosageUsage[];
  situation: Situation;
  errors: string[];
  onChange: (values: Partial<Rp>) => void;
  onAddMedicine: (medicine: Medicine) => void;
  onRemove: () => void;
}) {
  const [isAddingMedicine, setIsAddingMedicine] = useState(false);
  const { dosageForm } = rp.items[0].medicine;
  const sameForm = usages.filter((usage) => usage.dosageForm === dosageForm);
  const changeItem = (index: number, values: Partial<RpItem>) =>
    onChange({ items: rp.items.map((item, i) => (i === index ? { ...item, ...values } : item)) });

  return (
    <fieldset className="flex min-w-0 flex-col gap-3 rounded-lg bg-muted px-4 py-3">
      <legend className="sr-only">Rp {number}</legend>
      <div className="flex items-center gap-2.5">
        <span aria-hidden className="font-bold">
          Rp {number}
        </span>
        <span className="text-xs text-muted-foreground">{dosageForm}</span>
        <Button variant="ghost" size="xs" className="ml-auto text-muted-foreground" onClick={onRemove}>
          この Rp を消す
        </Button>
      </div>

      {rp.items.map((item, index) => (
        <ItemFields
          key={item.medicine.id}
          id={`${id}-${index}`}
          item={item}
          rp={rp}
          situation={situation}
          onChange={(values) => changeItem(index, values)}
          onRemove={rp.items.length > 1 ? () => onChange({ items: rp.items.filter((_, i) => i !== index) }) : undefined}
        />
      ))}

      {isAddingMedicine ? (
        <MedicineSearch
          id={`${id}-search`}
          autoFocus
          medicines={medicines.filter(
            (m) => m.dosageForm === dosageForm && !rp.items.some((item) => item.medicine.id === m.id),
          )}
          onSelect={(medicine) => {
            onAddMedicine(medicine);
            setIsAddingMedicine(false);
          }}
        />
      ) : (
        <Button variant="ghost" size="sm" className="self-start text-info" onClick={() => setIsAddingMedicine(true)}>
          同じ用法の薬を足す
        </Button>
      )}

      <div className="flex items-end gap-3">
        <Field id={`${id}-usage`} label="用法" className="w-48">
          <OptionSelect
            id={`${id}-usage`}
            className="bg-background"
            value={rp.usage?.name ?? null}
            options={sameForm.map((usage) => usage.name)}
            onChange={(name) =>
              onChange({
                usage: sameForm.find((usage) => usage.name === name),
                days: undefined,
                repeatCount: undefined,
              })
            }
          />
        </Field>
        {dosageForm === "内用" &&
          (rp.usage?.isAsNeeded ? (
            <NumberInput
              label="回数"
              unit="回分"
              value={rp.repeatCount}
              onChange={(repeatCount) => onChange({ repeatCount })}
            />
          ) : (
            <NumberInput label="日数" unit="日分" value={rp.days} onChange={(days) => onChange({ days })} />
          ))}
        <Field id={`${id}-note`} label="補足" className="flex-1">
          <Input
            id={`${id}-note`}
            className="bg-background"
            maxLength={500}
            value={rp.usageNote ?? ""}
            onChange={(event) => onChange({ usageNote: event.target.value || undefined })}
          />
        </Field>
      </div>

      {errors.length > 0 && (
        <ul role="alert" className="text-[0.8125rem] text-problem">
          {errors.map((error) => (
            <li key={error}>{error}</li>
          ))}
        </ul>
      )}
    </fieldset>
  );
}

/** 薬 1 種類の用量と、後発品の指定、コメント */
function ItemFields({
  id,
  item,
  rp,
  situation,
  onChange,
  onRemove,
}: {
  id: string;
  item: RpItem;
  rp: Rp;
  situation: Situation;
  onChange: (values: Partial<RpItem>) => void;
  onRemove?: () => void;
}) {
  const { name, unit, isNarcotic } = item.medicine;
  const { today: answer } = usePregnancyAnswers(situation.patient?.id);
  const [showsMore, setShowsMore] = useState(!!item.comment || !!item.source);

  return (
    <div className="flex flex-col gap-2 rounded-md bg-background p-3">
      <div className="flex items-center gap-2.5">
        <span className="flex min-w-0 flex-1 items-center gap-2 font-bold">
          {name}
          {isNarcotic && <Badge variant="problem">麻薬</Badge>}
        </span>
        <NumberInput
          label={`${name}の用量（${doseLabel(rp)}）`}
          prefix={doseLabel(rp)}
          unit={unit}
          value={item.dose || undefined}
          onChange={(dose) => onChange({ dose: dose ?? 0 })}
        />
        <OptionSelect
          id={`${id}-substitution`}
          label={`${name}の後発品の指定`}
          className="w-32"
          value={item.genericSubstitution ?? NOT_SPECIFIED}
          options={SUBSTITUTIONS}
          onChange={(value) =>
            onChange({
              genericSubstitution: value === NOT_SPECIFIED ? undefined : (value as RpItem["genericSubstitution"]),
              substitutionReason: undefined,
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
            value={item.substitutionReason ?? null}
            options={SUBSTITUTION_REASONS}
            onChange={(value) => onChange({ substitutionReason: value ?? undefined })}
          />
        </div>
      )}
      {showsMore && (
        <div className="flex items-center gap-2.5">
          {situation.isInpatient && (
            <OptionSelect
              id={`${id}-source`}
              label={`${name}をどこから使うか`}
              className="w-32"
              value={item.source ?? HOSPITAL_STOCK}
              options={SOURCES}
              onChange={(value) =>
                onChange({ source: value === HOSPITAL_STOCK ? undefined : (value as RpItem["source"]) })
              }
            />
          )}
          <Input
            aria-label={`${name}のコメント`}
            className="flex-1"
            placeholder="コメント。例：一包化"
            maxLength={200}
            value={item.comment ?? ""}
            onChange={(event) => onChange({ comment: event.target.value || undefined })}
          />
          <label className="flex items-center gap-1.5 text-xs whitespace-nowrap">
            <input
              type="checkbox"
              className="size-4 accent-primary"
              checked={item.printsComment ?? false}
              onChange={(event) => onChange({ printsComment: event.target.checked || undefined })}
            />
            備考欄に印字
          </label>
        </div>
      )}
      {situation.patient && needsOtcJudgement(item.medicine, situation.on) && (
        <OtcJudgementField
          id={`${id}-otc`}
          medicine={item.medicine}
          answer={answer}
          value={item.otcJudgement}
          onChange={(otcJudgement) => onChange({ otcJudgement })}
        />
      )}
    </div>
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
  value: number | undefined;
  onChange: (value: number | undefined) => void;
}) {
  return (
    <label className="flex items-center gap-1.5">
      <span className="sr-only">{label}</span>
      {prefix && <span aria-hidden>{prefix}</span>}
      <Input
        type="number"
        inputMode="decimal"
        min={0}
        className="w-18 bg-muted text-right ring-1 ring-border"
        value={value ?? ""}
        onChange={(event) => onChange(event.target.value === "" ? undefined : Number(event.target.value))}
      />
      <span className="whitespace-nowrap">{unit}</span>
    </label>
  );
}

function MedicineSearch({
  id,
  medicines,
  autoFocus,
  onSelect,
}: {
  id: string;
  medicines: Medicine[];
  autoFocus?: boolean;
  onSelect: (medicine: Medicine) => void;
}) {
  return (
    <SearchList
      id={id}
      label="薬の名前"
      items={medicines}
      fields={(medicine) => [medicine.name]}
      itemKey={(medicine) => medicine.id}
      placeholder={`薬の名前を ${MIN_KEYWORD} 文字以上入れる`}
      minLength={MIN_KEYWORD}
      autoFocus={autoFocus}
      onSelect={onSelect}
    >
      {(medicine) => (
        <>
          <span className="font-bold">{medicine.name}</span>
          <span className="text-xs text-muted-foreground">{medicine.dosageForm}</span>
          {medicine.isOtcSimilar && <span className="ml-auto text-xs text-pending">特別の料金の対象</span>}
        </>
      )}
    </SearchList>
  );
}
