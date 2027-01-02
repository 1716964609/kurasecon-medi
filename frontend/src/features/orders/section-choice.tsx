"use client";

import { OptionSelect } from "@/components/form";
import { Input } from "@/components/ui/input";
import { graphql } from "@/gql";
import type { ProcedureChoicesQuery } from "@/gql/graphql";
import { toHalfWidth } from "@/lib/format";
import { useData } from "@/lib/query";
import type { Setting } from "./item-search";
import type { PickedItem } from "./picked-items";

const CHOICES = graphql(`
  query ProcedureChoices($sectionCode: String!, $on: Date, $setting: MedicalProcedureMasterSetting) {
    procedureChoices(sectionCode: $sectionCode, on: $on, setting: $setting) {
      values {
        name
        options
      }
      procedures {
        code
        name
        points
        itemKind
        choiceCondition
      }
    }
  }
`);

/** 面積や長さで項目の分かれる区分の、項目と値（BR-527） */
export function useProcedureChoices(sectionCode: string | undefined, on: string, setting: Setting | undefined) {
  const { data } = useData(
    CHOICES,
    { sectionCode: sectionCode ?? "", on, setting },
    { enabled: sectionCode !== undefined },
  );
  return sectionCode === undefined ? undefined : data?.procedureChoices;
}

type Procedure = ProcedureChoicesQuery["procedureChoices"]["procedures"][number];
export type ChoiceValues = Record<string, string>;

/** 値の単位。ないものは、選択肢から選ぶ値 */
const UNITS: Record<string, string> = { 面積: "cm²", 長径: "cm", 長さ: "cm", 時間: "分", 枚数: "枚" };

/** 「面積>=100; 面積<=499.99」のような条件に、値が合うか。まだ入れていない値があれば、合わないとする */
function fits({ choiceCondition }: Procedure, values: ChoiceValues) {
  if (!choiceCondition) return false;
  return choiceCondition.split(";").every((part) => {
    const [, name, sign, expected] = /^\s*(.+?)(>=|<=|=)(.*?)\s*$/.exec(part) ?? [];
    const value = values[name]?.trim();
    if (!value) return false;
    if (sign === ">=") return Number(value) >= Number(expected);
    if (sign === "<=") return Number(value) <= Number(expected);
    return expected.split("|").includes(value);
  });
}

/** 「面積=120」を 1 行に一つ書いたもの */
export const parseValues = (text: string | null | undefined): ChoiceValues =>
  Object.fromEntries(
    (text ?? "").split("\n").flatMap((line) => {
      const at = line.indexOf("=");
      return at > 0 ? [[line.slice(0, at).trim(), line.slice(at + 1).trim()]] : [];
    }),
  );

/** 区分だけを決めた項目に、値を入れる。一つに決まったら、その名前を見せる */
export function SectionValues({
  item,
  sectionCode,
  on,
  setting,
  hint,
  action,
  onChange,
}: {
  item: Pick<PickedItem, "key" | "name" | "values">;
  sectionCode: string;
  on: string;
  setting?: Setting;
  /** まだ一つに決まらないときの説明 */
  hint: string;
  /** 一つに決まったときに押せるボタン */
  action?: (code: string) => React.ReactNode;
  onChange: (values: ChoiceValues) => void;
}) {
  const choices = useProcedureChoices(sectionCode, on, setting);
  if (!choices) return null;
  const values = item.values ?? {};
  const found = choices.procedures.filter((procedure) => procedure.itemKind === "基本" && fits(procedure, values));
  return (
    <div className="flex basis-full flex-wrap items-center gap-x-4 gap-y-2 pb-1">
      {choices.values.map(({ name, options }) =>
        options.length > 0 ? (
          <OptionSelect
            key={name}
            id={`${item.key}-${name}`}
            label={`${item.name}の${name}`}
            placeholder={name}
            className="max-w-full whitespace-normal data-[size=default]:h-auto data-[size=default]:min-h-9"
            value={values[name] ?? ""}
            options={options.map((option) => ({ value: option, label: option.replace("()", "") }))}
            onChange={(value) => onChange({ ...values, [name]: value ?? "" })}
          />
        ) : (
          <label key={name} className="flex items-center gap-2">
            <span className="text-xs text-muted-foreground">{name}</span>
            <Input
              type="number"
              min={0}
              step="any"
              aria-label={`${item.name}の${name}`}
              className="w-24 text-right"
              value={values[name] ?? ""}
              onChange={(event) => onChange({ ...values, [name]: event.target.value })}
            />
            <span className="text-xs">{UNITS[name]}</span>
          </label>
        ),
      )}
      <div role="status" className="flex basis-full flex-wrap items-center gap-x-3 gap-y-1 text-xs">
        {found.length === 1 ? (
          <>
            <span className="font-bold text-accent-foreground">
              {toHalfWidth(found[0].name)}　{Number(found[0].points).toLocaleString()} 点
            </span>
            {action?.(found[0].code)}
          </>
        ) : (
          <span className="text-muted-foreground">{hint}</span>
        )}
      </div>
    </div>
  );
}
