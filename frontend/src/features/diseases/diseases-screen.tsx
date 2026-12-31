"use client";

import { PlusIcon } from "lucide-react";
import { useState } from "react";
import { Chips } from "@/components/chips";
import { DataTable } from "@/components/data-table";
import { FormDialog } from "@/components/form-dialog";
import { PatientLayout, withPatient } from "@/components/layout/patient-layout";
import { Loaded } from "@/components/loaded";
import { Badge } from "@/components/ui/badge";
import { Button } from "@/components/ui/button";
import { DpcDialog } from "@/features/inpatient-billing/dpc-dialog";
import { useEncounters } from "@/features/patient/encounters";
import { graphql } from "@/gql";
import { formatShortDate } from "@/lib/format";
import { useDoctors, useIsDpcWard } from "@/lib/masters";
import { useAction } from "@/lib/query";
import { useMe } from "@/lib/use-me";
import { OUTCOMES, useCombinations, useDiseases, type DiseaseView } from "./disease";
import { DiseaseDialog } from "./disease-dialog";

const UPDATE_OUTCOMES = graphql(`
  mutation UpdateDiseaseOutcomes($ids: [Long!]!, $outcome: PatientDiseaseOutcome!, $endDate: Date!, $doctorId: Long) {
    updateDiseaseOutcomes(ids: $ids, outcome: $outcome, endDate: $endDate, doctorId: $doctorId) {
      disease {
        id
      }
    }
  }
`);

const VIEWS = ["続いている", "転帰あり", "すべて"] as const;

/** S08 疾患（UC-029） */
export const DiseasesScreen = withPatient(function Diseases({ patient, now }) {
  const act = useAction();
  const today = now.slice(0, 10);
  const query = useDiseases(patient.id);
  const combinations = useCombinations(patient.id, today);
  const isDoctor = useMe()?.staff.role === "医師";
  const doctors = useDoctors(today);
  const [view, setView] = useState<(typeof VIEWS)[number]>("続いている");
  const [checked, setChecked] = useState<string[]>([]);
  const [isSettingOutcome, setIsSettingOutcome] = useState(false);
  const [isCoding, setIsCoding] = useState(false);
  const [editing, setEditing] = useState<DiseaseView | "追加" | null>(null);

  const stay = useEncounters(patient.id, today)?.activeStay;
  const usesDpc = useIsDpcWard(stay?.ward?.name);
  const combinationName = (id: number | null) =>
    id ? (combinations.find((c) => c.id === id)?.name ?? "終わった保険") : "すべて";

  return (
    <PatientLayout patientId={patient.id} now={now} currentTab="疾患">
      <div className="flex items-center gap-2.5">
        <Chips
          label="表示"
          options={VIEWS}
          value={view}
          onChange={(value) => {
            setView(value);
            setChecked([]);
          }}
        />
        <div className="ml-auto flex gap-2.5">
          {usesDpc && (
            <Button variant="secondary" onClick={() => setIsCoding(true)}>
              DPC 分類
            </Button>
          )}
          <Button variant="secondary" disabled={checked.length === 0} onClick={() => setIsSettingOutcome(true)}>
            転帰を入れる
          </Button>
          <Button className="font-bold" onClick={() => setEditing("追加")}>
            <PlusIcon data-icon="inline-start" aria-hidden />
            傷病名を追加
          </Button>
        </div>
      </div>
      <Loaded query={query}>
        {({ patientDiseases }) => (
          <DataTable
            rows={patientDiseases
              .filter(({ disease }) => view === "すべて" || (view === "転帰あり") === (disease.outcome !== null))
              .map((item) => ({ ...item, id: String(item.disease.id) }))}
            title={({ disease }) => disease.displayName}
            titleHeader="傷病名"
            detail={({ master }) => master.icd10Code}
            checked={checked}
            onCheck={setChecked}
            columns={[
              {
                header: "区分",
                width: "w-48",
                cell: ({ disease }) => (
                  <span className="flex gap-1.5">
                    {disease.isMain && <Badge variant="secondary">主病</Badge>}
                    {disease.isSuspected && <Badge variant="pending">疑い</Badge>}
                    {disease.status === "未承認" && <Badge variant="pending">未承認</Badge>}
                    <span>{disease.scope}</span>
                  </span>
                ),
              },
              ...(stay
                ? [
                    {
                      header: "DPC での役割",
                      width: "w-48",
                      cell: ({ disease }: DiseaseView) => disease.dpcRole ?? "―",
                    },
                  ]
                : []),
              {
                header: "載せるレセプト",
                width: "w-36",
                cell: ({ disease }) =>
                  disease.showsOnReceipt ? combinationName(disease.insuranceCombinationId) : "載せない",
              },
              { header: "開始日", width: "w-24", cell: ({ disease }) => formatShortDate(disease.startDate) },
              {
                header: "転帰",
                width: "w-32",
                cell: ({ disease }) =>
                  disease.outcome ? `${disease.outcome}　${formatShortDate(disease.endDate!)}` : "―",
              },
              {
                header: "操作",
                width: "w-18",
                cell: (item) => (
                  <Button
                    variant="ghost"
                    size="xs"
                    aria-label={`${item.disease.displayName}を直す`}
                    onClick={() => setEditing(item)}
                  >
                    直す
                  </Button>
                ),
              },
            ]}
            empty="傷病名はありません。"
          />
        )}
      </Loaded>

      {editing && (
        <DiseaseDialog
          patientId={patient.id}
          record={editing === "追加" ? undefined : editing}
          today={today}
          isInpatient={!!stay}
          doctorId={stay?.doctor?.id ?? null}
          onClose={() => setEditing(null)}
        />
      )}
      <FormDialog
        open={isSettingOutcome}
        onOpenChange={setIsSettingOutcome}
        title="転帰を入れる"
        description={`選んだ ${checked.length} 件に、同じ転帰を入れます。`}
        fields={[
          { name: "outcome", label: "転帰", type: "select", options: OUTCOMES, required: true, width: "half" },
          { name: "endDate", label: "転帰日", type: "date", required: true, width: "half" },
          {
            name: "doctor",
            label: "確認を頼む医師",
            type: "select",
            options: doctors,
            required: true,
            when: () => !isDoctor,
          },
        ]}
        initial={{ endDate: today, doctor: stay?.doctor ? String(stay.doctor.id) : "" }}
        onSave={async ({ outcome, endDate, doctor }) => {
          await act(UPDATE_OUTCOMES, {
            ids: checked.map(Number),
            outcome: outcome as (typeof OUTCOMES)[number],
            endDate,
            doctorId: doctor ? Number(doctor) : null,
          });
          setChecked([]);
          setIsSettingOutcome(false);
        }}
      />
      {isCoding && stay && <DpcDialog hospitalizationId={stay.hospitalization.id} onClose={() => setIsCoding(false)} />}
    </PatientLayout>
  );
});
