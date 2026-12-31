"use client";

import { useState } from "react";
import { DataTable } from "@/components/data-table";
import { FormDialog } from "@/components/form-dialog";
import { Section } from "@/components/section";
import { Button } from "@/components/ui/button";
import { graphql } from "@/gql";
import type { MedicalCategoriesQuery } from "@/gql/graphql";
import { formatPeriod } from "@/lib/format";
import { useAction, useData } from "@/lib/query";

const STAY = graphql(`
  query StayForMedicalCategory($patientId: Long!) {
    hospitalizations(patientId: $patientId) {
      hospitalization {
        id
        status
      }
      ward {
        wardType
      }
    }
  }
`);

const MEDICAL_CATEGORIES = graphql(`
  query MedicalCategories($hospitalizationId: Long!) {
    medicalCategories(hospitalizationId: $hospitalizationId) {
      id
      medicalCategory
      targetCategory
      startDate
      endDate
    }
  }
`);

const REGISTER = graphql(`
  mutation RegisterMedicalCategory($hospitalizationId: Long!, $input: MedicalCategoryInput!) {
    registerMedicalCategory(hospitalizationId: $hospitalizationId, input: $input) {
      id
    }
  }
`);

const UPDATE = graphql(`
  mutation UpdateMedicalCategory($id: Long!, $input: MedicalCategoryInput!) {
    updateMedicalCategory(id: $id, input: $input) {
      id
    }
  }
`);

type MedicalCategory = MedicalCategoriesQuery["medicalCategories"][number];

/** 医療区分で入院料が変わる病棟 */
const TARGET_WARDS = ["療養", "障害者施設等"];

/** 対象の病棟に入院している患者だけに出す（UC-030 の A4） */
export function MedicalCategoriesSection({ patientId, today }: { patientId: number; today: string }) {
  const { data } = useData(STAY, { patientId });
  const stay = data?.hospitalizations.find(
    ({ hospitalization: h }) => h.status === "入院中" || h.status === "退院予定",
  );
  if (!stay?.ward || !TARGET_WARDS.includes(stay.ward.wardType)) return null;
  return <MedicalCategories hospitalizationId={stay.hospitalization.id} today={today} />;
}

function MedicalCategories({ hospitalizationId, today }: { hospitalizationId: number; today: string }) {
  const act = useAction();
  const { data } = useData(MEDICAL_CATEGORIES, { hospitalizationId });
  const [target, setTarget] = useState<{ category?: MedicalCategory } | null>(null);
  const current = target?.category;

  return (
    <Section
      title="医療区分"
      actions={
        <Button variant="secondary" size="sm" onClick={() => setTarget({})}>
          登録する
        </Button>
      }
    >
      <DataTable
        rows={(data?.medicalCategories ?? []).map((category) => ({ id: String(category.id), category }))}
        title={({ category }) => `医療区分${category.medicalCategory}`}
        titleHeader="区分"
        columns={[
          { header: "対象", width: "w-1/2", cell: ({ category }) => category.targetCategory },
          { header: "期間", width: "w-44", cell: ({ category }) => formatPeriod(category.startDate, category.endDate) },
          {
            header: "",
            key: "edit",
            width: "w-16",
            cell: ({ category }) => (
              <Button
                variant="ghost"
                size="xs"
                className="text-info hover:text-info"
                onClick={() => setTarget({ category })}
              >
                直す
              </Button>
            ),
          },
        ]}
        empty="医療区分は、まだ登録していません。"
      />
      {target && (
        <FormDialog
          open
          onOpenChange={(open) => !open && setTarget(null)}
          title={current ? "医療区分を直す" : "医療区分を登録"}
          fields={[
            {
              name: "medicalCategory",
              label: "医療区分",
              type: "select",
              options: ["1", "2", "3"],
              required: true,
            },
            { name: "targetCategory", label: "対象になる状態", required: true },
            { name: "startDate", label: "開始日", type: "date", required: true, width: "half" },
            { name: "endDate", label: "終了日", type: "date", width: "half" },
          ]}
          initial={{
            medicalCategory: String(current?.medicalCategory ?? ""),
            targetCategory: current?.targetCategory ?? "",
            startDate: current?.startDate ?? today,
            endDate: current?.endDate ?? "",
          }}
          onSave={async ({ medicalCategory, targetCategory, startDate, endDate }) => {
            const input = {
              medicalCategory: Number(medicalCategory),
              targetCategory,
              startDate,
              endDate: endDate || null,
            };
            await (current ? act(UPDATE, { id: current.id, input }) : act(REGISTER, { hospitalizationId, input }));
            setTarget(null);
          }}
        />
      )}
    </Section>
  );
}
