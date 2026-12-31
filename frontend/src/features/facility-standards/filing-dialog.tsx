"use client";

import { useState } from "react";
import { FormDialog } from "@/components/form-dialog";
import { Loaded } from "@/components/loaded";
import { Notice } from "@/components/notice";
import { Refusal } from "@/components/refusal";
import { Button } from "@/components/ui/button";
import {
  Dialog,
  DialogContent,
  DialogDescription,
  DialogFooter,
  DialogHeader,
  DialogTitle,
} from "@/components/ui/dialog";
import { graphql } from "@/gql";
import type { FacilityFilingQuery } from "@/gql/graphql";
import { downloadCsvText } from "@/lib/download";
import { formatShortDate } from "@/lib/format";
import { useAction, useData } from "@/lib/query";
import { useSubmit } from "@/lib/use-submit";
import { ResultDialog } from "./result-dialog";
import { describeThreshold, describeValue } from "./standards";

const FILING = graphql(`
  query FacilityFiling($id: Long!) {
    facilityFiling(id: $id) {
      canSubmit
      formNumbers
      standard {
        id
        name
        notation
      }
      criteria {
        from
        to
        months
        shortage
        criterion {
          ...CriterionFields
        }
        result {
          ...CriterionResultFields
        }
      }
    }
  }
`);

const RECALCULATE = graphql(`
  mutation RecalculateFacilityFiling($id: Long!) {
    recalculateFacilityFiling(id: $id) {
      canSubmit
    }
  }
`);

const EXPORT = graphql(`
  query ExportFacilityFiling($id: Long!) {
    exportFacilityFiling(id: $id)
  }
`);

const SUBMIT = graphql(`
  mutation SubmitFacilityFiling($id: Long!, $submittedOn: Date) {
    submitFacilityFiling(id: $id, submittedOn: $submittedOn) {
      id
    }
  }
`);

type FilingCriterion = Pick<FacilityFilingQuery["facilityFiling"]["criteria"][number], "criterion" | "result" | "to">;

/** 届出の準備。使う様式と、足りない条件を見て、提出を記録する（UC-056 の手順 2～4） */
export function FilingDialog({
  standardId: id,
  today,
  onClose,
}: {
  standardId: number;
  today: string;
  onClose: () => void;
}) {
  const act = useAction();
  const { isSending, reasons, submit } = useSubmit();
  const [isSubmitting, setIsSubmitting] = useState(false);
  const [entering, setEntering] = useState<FilingCriterion | null>(null);
  const query = useData(FILING, { id });
  const filing = query.data?.facilityFiling;

  return (
    <Dialog open onOpenChange={(open) => !open && onClose()}>
      <DialogContent className="flex max-h-[calc(100dvh-4rem)] flex-col sm:max-w-2xl">
        <DialogHeader>
          <DialogTitle>届出の準備</DialogTitle>
          <DialogDescription>{filing?.standard.name}</DialogDescription>
        </DialogHeader>
        <div className="flex min-h-0 flex-col gap-3 overflow-y-auto">
          <Loaded query={query}>
            {({ facilityFiling: { criteria, formNumbers, canSubmit } }) => (
              <>
                <p>使う様式　{formNumbers.length > 0 ? formNumbers.join("、") : "登録されていません"}</p>
                {criteria.map(({ criterion, result, from, to, months, shortage }) => (
                  <Notice
                    key={criterion.id}
                    tone={shortage ? "problem" : "done"}
                    title={criterion.name}
                    action="実績を入れる"
                    onAction={() => setEntering({ criterion, result, to })}
                  >
                    実績 {describeValue(result)}　基準 {describeThreshold(criterion)}　期間 {formatShortDate(from)}～
                    {formatShortDate(to)}（{months} か月）
                    {shortage && <p>{shortage}</p>}
                  </Notice>
                ))}
                {criteria.length === 0 && (
                  <Notice tone="info">この略称の条件は、まだ登録されていません。「算定ルール」で登録できます。</Notice>
                )}
                {!canSubmit && <Notice tone="problem">足りない条件があるので、まだ提出できません。</Notice>}
              </>
            )}
          </Loaded>
          <Refusal reasons={reasons} />
        </div>
        <DialogFooter>
          <Button
            variant="secondary"
            className="mr-auto"
            disabled={isSending}
            onClick={() => submit(() => act(RECALCULATE, { id }))}
          >
            実績を計算し直す
          </Button>
          <Button
            variant="secondary"
            disabled={isSending || !filing}
            onClick={() =>
              submit(async () => {
                const { exportFacilityFiling } = await act(EXPORT, { id }, []);
                downloadCsvText(`届出_${filing?.standard.notation}.csv`, exportFacilityFiling);
              })
            }
          >
            様式に書く内容を出力
          </Button>
          <Button disabled={!filing?.canSubmit} onClick={() => setIsSubmitting(true)}>
            提出を記録する
          </Button>
        </DialogFooter>
        {entering && (
          <ResultDialog
            standardId={id}
            criterion={entering.criterion}
            yearMonth={entering.to.slice(0, 7)}
            result={entering.result}
            onClose={() => setEntering(null)}
          />
        )}
        {isSubmitting && (
          <FormDialog
            open
            onOpenChange={setIsSubmitting}
            title="提出を記録する"
            description="届出書と資料の写しは、医療機関に保存してください。"
            fields={[{ name: "submittedOn", label: "提出日", type: "date", required: true }]}
            initial={{ submittedOn: today }}
            onSave={async ({ submittedOn }) => {
              await act(SUBMIT, { id, submittedOn });
              onClose();
            }}
          />
        )}
      </DialogContent>
    </Dialog>
  );
}
