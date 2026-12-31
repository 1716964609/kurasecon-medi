"use client";

import { FormDialog } from "@/components/form-dialog";
import { graphql } from "@/gql";
import type { NursingPlansQuery } from "@/gql/graphql";
import { toLocal, toOffset } from "@/lib/format";
import { useAction, useData } from "@/lib/query";

const PLANS = graphql(`
  query NursingPlans($patientId: Long!) {
    nursingPlans(patientId: $patientId) {
      plan {
        id
        plan
        startedAt
        endedAt
        endReason
      }
      problem {
        ...ProblemName
      }
    }
  }

  fragment ProblemName on NursingProblem {
    id
    largeItem
    middleItem
    smallItem
  }
`);

const PROBLEMS = graphql(`
  query NursingProblems {
    nursingProblems {
      ...ProblemName
      template
    }
  }
`);

const REGISTER = graphql(`
  mutation RegisterNursingPlan($patientId: Long!, $input: NursingPlanInput!) {
    registerNursingPlan(patientId: $patientId, input: $input) {
      plan {
        id
      }
    }
  }
`);

const UPDATE = graphql(`
  mutation UpdateNursingPlan($id: Long!, $plan: String!) {
    updateNursingPlan(id: $id, plan: $plan) {
      plan {
        id
      }
    }
  }
`);

const END = graphql(`
  mutation EndNursingPlan($id: Long!, $endedAt: DateTime!, $reason: String!) {
    endNursingPlan(id: $id, endedAt: $endedAt, reason: $reason) {
      plan {
        id
      }
    }
  }
`);

export type NursingPlanView = NursingPlansQuery["nursingPlans"][number];

export const useNursingPlans = (patientId: number) => useData(PLANS, { patientId });

export const problemName = ({ largeItem, middleItem, smallItem }: NursingPlanView["problem"]) =>
  [largeItem, middleItem, smallItem].filter(Boolean).join("／");

/** 看護計画を立てる、直す（UC-031）。直せるのは内容だけ */
export function NursingPlanDialog({
  patientId,
  view,
  now,
  onClose,
}: {
  patientId: number;
  view?: NursingPlanView;
  now: string;
  onClose: () => void;
}) {
  const act = useAction();
  const problems = useData(PROBLEMS, {}, { enabled: !view }).data?.nursingProblems ?? [];
  return (
    <FormDialog
      open
      wide
      onOpenChange={(open) => !open && onClose()}
      title={view ? "看護計画を直す" : "看護計画を立てる"}
      description={view && problemName(view.problem)}
      fields={[
        ...(view
          ? []
          : [
              {
                name: "problem",
                label: "看護問題（大／中／小）",
                type: "search" as const,
                options: problems.map((problem) => ({ value: String(problem.id), label: problemName(problem) })),
                required: true,
              },
              {
                name: "startedAt",
                label: "開始日時",
                type: "datetime-local" as const,
                required: true,
                width: "half" as const,
              },
            ]),
        { name: "plan", label: "計画の内容", type: "textarea", required: true },
      ]}
      initial={{ plan: view?.plan.plan ?? "", startedAt: now }}
      onValuesChange={(values, changed) =>
        changed === "problem"
          ? { ...values, plan: problems.find(({ id }) => String(id) === values.problem)?.template ?? "" }
          : values
      }
      onSave={async ({ problem, startedAt, plan }) => {
        await (view
          ? act(UPDATE, { id: view.plan.id, plan })
          : act(REGISTER, {
              patientId,
              input: { nursingProblemId: Number(problem), startedAt: toOffset(startedAt), plan },
            }));
        onClose();
      }}
    />
  );
}

/** 看護計画を終える（UC-031 の A1） */
export function EndPlanDialog({ view, now, onClose }: { view: NursingPlanView; now: string; onClose: () => void }) {
  const act = useAction();
  return (
    <FormDialog
      open
      onOpenChange={(open) => !open && onClose()}
      title="看護計画を終える"
      description={problemName(view.problem)}
      fields={[
        { name: "endedAt", label: "終了日時", type: "datetime-local", required: true },
        { name: "reason", label: "終了の理由", required: true, maxLength: 200 },
      ]}
      initial={{ endedAt: toLocal(now), reason: "問題が解決した" }}
      action="終える"
      onSave={async ({ endedAt, reason }) => {
        await act(END, { id: view.plan.id, endedAt: toOffset(endedAt), reason });
        onClose();
      }}
    />
  );
}
