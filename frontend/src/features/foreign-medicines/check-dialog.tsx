"use client";

import { FormDialog, YES, type FormValues } from "@/components/form-dialog";
import { Loaded } from "@/components/loaded";
import { Notice } from "@/components/notice";
import { Button } from "@/components/ui/button";
import { MedicineSearch } from "@/features/orders/item-search";
import { graphql } from "@/gql";
import { useAction, useData } from "@/lib/query";
import { useMe } from "@/lib/use-me";
import { nameOf, type PatientForeignMedicine } from "./foreign-medicine";

const CANDIDATE = graphql(`
  query ForeignMedicineCandidate($id: Long!) {
    foreignMedicineCandidate(id: $id) {
      ...ForeignMedicineReadingFields
    }
  }
`);

const CHECK = graphql(`
  mutation CheckForeignMedicine($id: Long!, $input: ForeignMedicineInput!) {
    checkForeignMedicine(id: $id, input: $input) {
      ...PatientForeignMedicineFields
    }
  }
`);

const MARK_UNKNOWN = graphql(`
  mutation GiveUpForeignMedicine($id: Long!) {
    markForeignMedicineUnknown(id: $id) {
      ...PatientForeignMedicineFields
    }
  }
`);

const COUNTRIES = ["中国", "韓国", "台湾", "ベトナム", "ネパール", "フィリピン", "米国", "ブラジル", "その他"];
const FORMS = ["錠剤", "カプセル", "顆粒、散", "シロップ、液", "軟膏、クリーム", "貼り薬", "点眼", "注射", "その他"];

type IngredientRow = { name?: string; strength?: string; facility?: string };
const rowsOf = (value: string | undefined): IngredientRow[] => (value ? JSON.parse(value) : []);

/** 採用薬は、番号と名前を一緒に持ち回る */
const facilityOf = (value: string | undefined): { id: number; name: string } | null =>
  value ? JSON.parse(value) : null;

/** 薬剤師が、公式の説明書で成分と含量を確かめる（UC-100 の手順 7、8） */
export function CheckDialog({
  view,
  today,
  onClose,
}: {
  view: PatientForeignMedicine;
  today: string;
  onClose: () => void;
}) {
  const act = useAction();
  const me = useMe()?.staff;
  const query = useData(CANDIDATE, { id: view.record.id });

  return (
    <Loaded query={query}>
      {({ foreignMedicineCandidate: { candidate, known } }) => {
        // 確かめ直すとき、または辞書に同じ承認番号の薬があるときは、その内容から始める
        const saved = view.medicine ?? known;
        const base = saved?.medicine ?? candidate;
        const ingredients: IngredientRow[] = saved
          ? saved.ingredients.map(({ name, strength, facilityMedicineId, facilityMedicineName }) => ({
              name,
              strength: strength ?? "",
              facility: facilityMedicineId
                ? JSON.stringify({ id: facilityMedicineId, name: facilityMedicineName })
                : "",
            }))
          : candidate.ingredients.map(({ name, strength }) => ({ name, strength: strength ?? "" }));

        const save = async (values: FormValues) => {
          await act(CHECK, {
            id: view.record.id,
            input: {
              foreignMedicineId: saved?.medicine.id ?? null,
              country: values.country,
              name: values.name,
              genericName: values.genericName || null,
              approvalNumber: values.approvalNumber || null,
              dosageForm: values.dosageForm || null,
              isTraditional: values.isTraditional === YES,
              sourceName: values.sourceName,
              sourceUrl: values.sourceUrl || null,
              ingredients: rowsOf(values.ingredients).map((row) => ({
                name: row.name!,
                strength: row.strength || null,
                facilityMedicineId: facilityOf(row.facility)?.id ?? null,
              })),
            },
          });
          onClose();
        };

        return (
          <FormDialog
            open
            onOpenChange={(open) => !open && onClose()}
            wide
            title={`成分を確かめる：${nameOf(view)}`}
            description="その国の公式の説明書を見て、成分と含量を確かめてください。"
            fields={[
              { name: "country", label: "国と地域", type: "select", options: COUNTRIES, required: true, width: "half" },
              { name: "approvalNumber", label: "承認番号", maxLength: 50, width: "half", placeholder: "例：国药准字…" },
              { name: "name", label: "箱に書かれた商品名", required: true, maxLength: 300, width: "half" },
              { name: "genericName", label: "箱に書かれた一般名", maxLength: 300, width: "half" },
              { name: "dosageForm", label: "剤形", type: "select", options: FORMS, width: "half" },
              { name: "isTraditional", label: "伝統薬（成分には、生薬の名前を書く）", type: "check", width: "half" },
              {
                name: "ingredients",
                label: "成分",
                type: "rows",
                required: true,
                columns: [
                  { name: "name", label: "国際的な一般名（INN）", required: true, maxLength: 200, width: "half" },
                  { name: "strength", label: "1 単位あたりの含量", maxLength: 50, width: "half" },
                  {
                    name: "facility",
                    label: "同じ成分の採用薬",
                    type: "custom",
                    render: ({ id, value, onChange }) => (
                      <FacilityMedicineInput id={id} value={value} today={today} onChange={onChange} />
                    ),
                  },
                ],
              },
              {
                name: "sourceName",
                label: "確かめた資料",
                required: true,
                maxLength: 300,
                width: "half",
                placeholder: "例：製造元の説明書",
              },
              { name: "sourceUrl", label: "資料の URL", maxLength: 500, width: "half" },
            ]}
            initial={{
              country: base.country ?? "",
              approvalNumber: base.approvalNumber ?? "",
              name: base.name ?? view.record.readText?.split("\n")[0] ?? "",
              genericName: base.genericName ?? "",
              dosageForm: base.dosageForm ?? "",
              isTraditional: saved?.medicine.isTraditional ? YES : "",
              ingredients: ingredients.length > 0 ? JSON.stringify(ingredients) : "",
              sourceName: saved?.medicine.sourceName ?? "",
              sourceUrl: saved?.medicine.sourceUrl ?? "",
            }}
            validate={({ sourceUrl }) => ({
              sourceUrl:
                sourceUrl && !/^https?:\/\//.test(sourceUrl) ? "https:// から始まる URL を入れてください。" : undefined,
            })}
            note={() => (
              <div className="flex flex-col gap-2.5">
                {me && me.occupation !== "薬剤師" && <Notice tone="pending">確定できるのは、薬剤師だけです。</Notice>}
                {view.record.readText && (
                  <Notice tone="info" title="箱から読んだ文字">
                    <span className="whitespace-pre-wrap">{view.record.readText}</span>
                  </Notice>
                )}
                {view.record.status !== "成分不明" && (
                  <Button
                    variant="ghost"
                    size="sm"
                    className="self-start text-problem hover:text-problem"
                    onClick={async () => {
                      await act(MARK_UNKNOWN, { id: view.record.id });
                      onClose();
                    }}
                  >
                    確かめられないので「成分不明」にする
                  </Button>
                )}
              </div>
            )}
            action="確かめた"
            onSave={save}
          />
        );
      }}
    </Loaded>
  );
}

function FacilityMedicineInput({
  id,
  value,
  today,
  onChange,
}: {
  id: string;
  value: string;
  today: string;
  onChange: (value: string) => void;
}) {
  const chosen = facilityOf(value);
  if (chosen) {
    return (
      <div className="flex h-9.5 items-center justify-between rounded-lg bg-muted pr-1.5 pl-3 font-medium">
        {chosen.name}
        <Button variant="ghost" size="xs" onClick={() => onChange("")}>
          選び直す
        </Button>
      </div>
    );
  }
  return (
    <MedicineSearch
      id={id}
      on={today}
      accepts={() => true}
      onSelect={({ facilityMedicine }) =>
        onChange(JSON.stringify({ id: facilityMedicine.id, name: facilityMedicine.name }))
      }
    />
  );
}
