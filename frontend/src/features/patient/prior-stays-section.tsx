"use client";

import { useState } from "react";
import { DataTable } from "@/components/data-table";
import { FormDialog, YES, type FormValues } from "@/components/form-dialog";
import { Loaded } from "@/components/loaded";
import { Notice } from "@/components/notice";
import { Section } from "@/components/section";
import { Button } from "@/components/ui/button";
import { graphql } from "@/gql";
import type { PriorHospitalizationInput, PriorStaysQuery } from "@/gql/graphql";
import { formatPeriod, formatShortDate } from "@/lib/format";
import { useAction, useData } from "@/lib/query";
import { useSubmit } from "@/lib/use-submit";

const PRIOR_STAYS = graphql(`
  query PriorStays($patientId: Long!) {
    hospitalizations(patientId: $patientId) {
      isStartDateUnverified
      hospitalization {
        id
        status
        admittedOn
        dischargedOn
        feeStartDate
        priorDays
      }
    }
    priorHospitalizations(patientId: $patientId) {
      id
      institutionName
      institutionCode
      admittedOn
      dischargedOn
      diseaseName
      feeKind
      source
      isSpecialRelation
      selectiveDays
    }
  }
`);
const PROPOSAL = graphql(`
  query StartDateProposal($hospitalizationId: Long!, $facts: StartDateFactsInput) {
    proposeStartDate(hospitalizationId: $hospitalizationId, facts: $facts) {
      basis
      feeStartDate
      priorDays
      reason
    }
  }
`);
const REGISTER = graphql(`
  mutation RegisterPriorStay($patientId: Long!, $input: PriorHospitalizationInput!) {
    registerPriorHospitalization(patientId: $patientId, input: $input) {
      id
    }
  }
`);
const UPDATE = graphql(`
  mutation UpdatePriorStay($id: Long!, $input: PriorHospitalizationInput!) {
    updatePriorHospitalization(id: $id, input: $input) {
      id
    }
  }
`);
const REMOVE = graphql(`
  mutation RemovePriorStay($id: Long!) {
    removePriorHospitalization(id: $id)
  }
`);
const CONFIRM = graphql(`
  mutation ConfirmStartDate($hospitalizationId: Long!, $facts: StartDateFactsInput) {
    confirmStartDate(hospitalizationId: $hospitalizationId, facts: $facts) {
      hospitalization {
        id
      }
    }
  }
`);

type PriorStay = PriorStaysQuery["priorHospitalizations"][number];

/** 過去の入院と、入院起算日の確認（UC-022） */
export function PriorStaysSection({ patientId }: { patientId: number }) {
  const query = useData(PRIOR_STAYS, { patientId });
  const [target, setTarget] = useState<{ record?: PriorStay } | null>(null);

  return (
    <Section
      title="過去の入院"
      note="過去 3 か月に、ほかの医療機関に入院していたかを尋ねます"
      actions={
        <Button variant="secondary" size="sm" onClick={() => setTarget({})}>
          足す
        </Button>
      }
    >
      <Loaded query={query}>
        {({ priorHospitalizations, hospitalizations }) => {
          const own = hospitalizations.filter(({ hospitalization }) => hospitalization.status === "退院済");
          // 起算日は、今の入院か予定について決める
          const stay = hospitalizations.find(({ hospitalization }) => hospitalization.status !== "退院済");
          return (
            <>
              <DataTable
                rows={[
                  ...priorHospitalizations.map((record) => ({ ...record, id: String(record.id), record })),
                  ...own.map(({ hospitalization }) => ({
                    ...hospitalization,
                    id: `own-${hospitalization.id}`,
                    institutionName: "自院",
                    diseaseName: null,
                    source: null,
                    record: undefined,
                  })),
                ]}
                title={(row) => row.institutionName}
                titleHeader="医療機関"
                columns={[
                  { header: "傷病名", width: "w-48", cell: (row) => row.diseaseName ?? "―" },
                  { header: "期間", width: "w-44", cell: (row) => formatPeriod(row.admittedOn, row.dischargedOn) },
                  { header: "根拠", width: "w-32", cell: (row) => row.source ?? "―" },
                  {
                    header: "操作",
                    width: "w-18",
                    cell: ({ record }) =>
                      record && (
                        <Button variant="ghost" size="xs" onClick={() => setTarget({ record })}>
                          直す
                        </Button>
                      ),
                  },
                ]}
                empty="過去の入院の記録はありません。"
              />
              {stay?.hospitalization.admittedOn && (
                <StartDate
                  hospitalizationId={stay.hospitalization.id}
                  feeStartDate={stay.hospitalization.feeStartDate}
                  priorDays={stay.hospitalization.priorDays}
                  isUnverified={stay.isStartDateUnverified}
                />
              )}
            </>
          );
        }}
      </Loaded>
      {target && <PriorStayDialog patientId={patientId} record={target.record} onClose={() => setTarget(null)} />}
    </Section>
  );
}

const FACTS = [
  { name: "isRecurrenceAfterCure", label: "前の病気が治ったあとに、再び発病した" },
  { name: "isMalignancyOrIntractableDisease", label: "悪性腫瘍か指定難病" },
] as const;

/** 続けて数えるか、新しく数え始めるかを示し、職員が確かめる（UC-022 の手順 4～6） */
function StartDate({
  hospitalizationId,
  feeStartDate,
  priorDays,
  isUnverified,
}: {
  hospitalizationId: number;
  feeStartDate: string | null;
  priorDays: number | null;
  isUnverified: boolean;
}) {
  const act = useAction();
  const { isSending, error, submit } = useSubmit();
  const [facts, setFacts] = useState({ isRecurrenceAfterCure: false, isMalignancyOrIntractableDisease: false });
  const { data } = useData(PROPOSAL, { hospitalizationId, facts });
  const proposal = data?.proposeStartDate;
  if (!proposal) return null;
  const isSame = !isUnverified && proposal.feeStartDate === feeStartDate && proposal.priorDays === (priorDays ?? 0);

  return (
    <Notice
      tone={isSame ? "done" : "pending"}
      title={isSame ? "入院起算日を確認しました" : "入院起算日をまだ確認していません"}
    >
      起算日 {formatShortDate(proposal.feeStartDate)}　以前から通算する日数 {proposal.priorDays} 日（{proposal.reason}）
      {proposal.basis.map((line) => (
        <p key={line}>{line}</p>
      ))}
      <div className="mt-2 flex flex-wrap items-center gap-x-5 gap-y-2">
        {FACTS.map(({ name, label }) => (
          <label key={name} className="flex items-center gap-2">
            <input
              type="checkbox"
              className="size-4 accent-primary"
              checked={facts[name]}
              onChange={(event) => setFacts({ ...facts, [name]: event.target.checked })}
            />
            {label}
          </label>
        ))}
        {!isSame && (
          <Button
            size="sm"
            className="ml-auto"
            disabled={isSending}
            onClick={() => submit(() => act(CONFIRM, { hospitalizationId, facts }))}
          >
            この起算日で確認する
          </Button>
        )}
      </div>
      {error && <p className="font-bold">{error}</p>}
    </Notice>
  );
}

/** D05 過去の入院 */
function PriorStayDialog({
  patientId,
  record,
  onClose,
}: {
  patientId: number;
  record?: PriorStay;
  onClose: () => void;
}) {
  const act = useAction();

  async function save(values: FormValues) {
    const input: PriorHospitalizationInput = {
      institutionName: values.institutionName,
      institutionCode: values.institutionCode || null,
      admittedOn: values.admittedOn,
      dischargedOn: values.dischargedOn || null,
      diseaseName: values.diseaseName || null,
      feeKind: values.feeKind || null,
      source: values.source as PriorStay["source"],
      isSpecialRelation: values.isSpecialRelation === YES,
      selectiveDays: values.selectiveDays ? Number(values.selectiveDays) : null,
    };
    await (record ? act(UPDATE, { id: record.id, input }) : act(REGISTER, { patientId, input }));
    onClose();
  }

  return (
    <FormDialog
      open
      wide
      onOpenChange={(open) => !open && onClose()}
      title={`過去の入院を${record ? "直す" : "登録"}`}
      description="退院証明書を受け取ります。はっきりしないときは、前の医療機関に電話で尋ねます。"
      fields={[
        { name: "institutionName", label: "医療機関名", required: true, width: "half" },
        { name: "institutionCode", label: "医療機関コード", width: "half" },
        { name: "admittedOn", label: "入院日", type: "date", required: true, width: "half" },
        { name: "dischargedOn", label: "退院日（直接移ってくるときは空）", type: "date", width: "half" },
        { name: "diseaseName", label: "傷病名", width: "half" },
        { name: "feeKind", label: "入院料の種類", width: "half" },
        {
          name: "source",
          label: "根拠",
          type: "select",
          options: ["退院証明書", "本人・家族", "電話で照会"],
          required: true,
          width: "half",
        },
        { name: "selectiveDays", label: "選定療養の計算に使う日数", type: "number", unit: "日", width: "half" },
        { name: "isSpecialRelation", label: "自院と特別の関係にある", type: "check" },
      ]}
      initial={
        record && {
          ...Object.fromEntries(Object.entries(record).map(([name, value]) => [name, String(value ?? "")])),
          isSpecialRelation: record.isSpecialRelation ? YES : "",
        }
      }
      onSave={save}
      onDelete={
        record &&
        (async () => {
          await act(REMOVE, { id: record.id });
          onClose();
        })
      }
    />
  );
}
