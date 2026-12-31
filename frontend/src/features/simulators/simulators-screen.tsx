"use client";

import { useState } from "react";
import { FormDialog, type FormValues } from "@/components/form-dialog";
import { DataTable } from "@/components/data-table";
import { ScreenTitle } from "@/components/layout/screen-title";
import { Loaded } from "@/components/loaded";
import { Notice } from "@/components/notice";
import { Section } from "@/components/section";
import { Badge } from "@/components/ui/badge";
import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import { graphql } from "@/gql";
import type { AcceptedClaimFilesQuery, IssueSimulatedNoticeMutationVariables } from "@/gql/graphql";
import { formatMonth } from "@/lib/format";
import { useAction, useData } from "@/lib/query";
import { useNow } from "@/lib/use-now";
import { useSubmit } from "@/lib/use-submit";
import { SettingsLayout } from "../settings/settings-layout";
import { isYes, numberOrNull, textOrNull } from "../settings/master-values";
import { Refusal } from "@/components/refusal";

const SET_QUALIFICATION = graphql(`
  mutation SetSimulatedQualificationSystem($isAvailable: Boolean!) {
    setSimulatedQualificationSystem(isAvailable: $isAvailable)
  }
`);

const SET_PAYMENT_MACHINE = graphql(`
  mutation SetSimulatedPaymentMachine($isAvailable: Boolean!) {
    setSimulatedPaymentMachine(isAvailable: $isAvailable)
  }
`);

const STATUS = graphql(`
  query SimulatorStatus {
    simulatorStatus {
      claimRejection
      isPaymentMachineAvailable
      isPrescriptionServiceAvailable
      isQualificationSystemAvailable
    }
  }
`);

const SET_PRESCRIPTION_SERVICE = graphql(`
  mutation SetSimulatedPrescriptionService($isAvailable: Boolean!) {
    setSimulatedPrescriptionService(isAvailable: $isAvailable)
  }
`);

const SET_CLAIM_REJECTION = graphql(`
  mutation SetSimulatedClaimRejection($reason: String) {
    setSimulatedClaimRejection(reason: $reason) {
      claimRejection
    }
  }
`);

const CLAIM_FILES = graphql(`
  query AcceptedClaimFiles($claimMonth: String!) {
    claimFiles(claimMonth: $claimMonth) {
      file {
        id
        payer
        fileName
        status
        receiptCount
      }
    }
  }
`);

const RETURN = graphql(`
  mutation ReturnSimulatedReceipts($claimFileId: Long!, $claims: [SimulatedReturnInput!]!) {
    returnSimulatedReceipts(claimFileId: $claimFileId, claims: $claims) {
      fileName
    }
  }
`);

const ISSUE = graphql(`
  mutation IssueSimulatedNotice(
    $claimFileId: Long!
    $kind: ReviewNoticeKind!
    $changes: [SimulatedReviewInput!]!
    $paidAmount: Decimal
  ) {
    issueSimulatedNotice(claimFileId: $claimFileId, kind: $kind, changes: $changes, paidAmount: $paidAmount) {
      fileName
    }
  }
`);

/** S38 シミュレーター。外のシステムの代わりに、相手側の動きを起こす（C-003） */
export function SimulatorsScreen() {
  const act = useAction();
  const status = useData(STATUS, {}).data?.simulatorStatus;
  return (
    <SettingsLayout current="シミュレーター">
      <ScreenTitle title="シミュレーター" note="検証用です。外のシステムにはつなぎません" />
      <div className="flex flex-col gap-7">
        <ul className="flex max-w-3xl flex-col gap-2.5">
          <SystemItem
            name="オンライン資格確認"
            note="故障のあいだ、外来受付の資格の確認は「応答なし」になります。架空のカードは「カードで受付」の画面で選びます"
            isAvailable={status?.isQualificationSystemAvailable}
            onChange={(isAvailable) => act(SET_QUALIFICATION, { isAvailable }, [STATUS])}
          />
          <SystemItem
            name="電子処方箋管理サービス"
            note="故障のあいだ、電子処方箋の登録と取消が失敗します"
            isAvailable={status?.isPrescriptionServiceAvailable}
            onChange={(isAvailable) => act(SET_PRESCRIPTION_SERVICE, { isAvailable }, [STATUS])}
          />
          <SystemItem
            name="自動精算機"
            note="故障のあいだ、「自動精算機に送る」が断られます。患者の支払いは、送ったあとの画面で起こします"
            isAvailable={status?.isPaymentMachineAvailable}
            onChange={(isAvailable) => act(SET_PAYMENT_MACHINE, { isAvailable }, [STATUS])}
          />
          <ClaimRejectionItem reason={status?.claimRejection ?? null} />
        </ul>
        <ReviewPayerSection />
      </div>
    </SettingsLayout>
  );
}

function SystemItem({
  name,
  note,
  isAvailable,
  onChange,
}: {
  name: string;
  note: string;
  /** 届くまでは空 */
  isAvailable: boolean | undefined;
  onChange: (isAvailable: boolean) => Promise<unknown>;
}) {
  const { isSending, reasons, submit } = useSubmit();
  return (
    <li className="flex flex-col gap-2 rounded-lg bg-muted px-5 py-4">
      <div className="flex items-center justify-between gap-6">
        <div>
          <h3 className="flex items-center gap-2 font-bold">
            {name}
            {isAvailable !== undefined && (
              <Badge variant={isAvailable ? "done" : "problem"}>{isAvailable ? "動いています" : "故障中"}</Badge>
            )}
          </h3>
          <p className="text-xs text-muted-foreground">{note}</p>
        </div>
        <Button
          variant="secondary"
          size="sm"
          aria-label={`${name}を${isAvailable ? "故障" : "復旧"}させる`}
          disabled={isSending || isAvailable === undefined}
          onClick={() => submit(() => onChange(!isAvailable))}
        >
          {isAvailable === false ? "復旧させる" : "故障させる"}
        </Button>
      </div>
      <Refusal reasons={reasons} />
    </li>
  );
}

/** 請求ファイルの受付。理由を決めているあいだ、確認したファイルをすべて差し戻す */
function ClaimRejectionItem({ reason }: { reason: string | null }) {
  const act = useAction();
  const { isSending, reasons, submit } = useSubmit();
  const [isEditing, setIsEditing] = useState(false);
  const change = (next: string | null) => act(SET_CLAIM_REJECTION, { reason: next }, [STATUS]);
  return (
    <li className="flex flex-col gap-2 rounded-lg bg-muted px-5 py-4">
      <div className="flex items-center justify-between gap-6">
        <div>
          <h3 className="flex items-center gap-2 font-bold">
            請求ファイルの受付
            <Badge variant={reason === null ? "done" : "problem"}>
              {reason === null ? "内容だけで決めます" : "すべて差し戻します"}
            </Badge>
          </h3>
          <p className="text-xs text-muted-foreground">
            {reason === null
              ? "「請求ファイル」の画面で受付の結果を確かめたときに、ファイルを差し戻せます"
              : `理由　${reason}`}
          </p>
        </div>
        <Button
          variant="secondary"
          size="sm"
          disabled={isSending}
          onClick={() => (reason === null ? setIsEditing(true) : submit(() => change(null)))}
        >
          {reason === null ? "差し戻すようにする" : "元に戻す"}
        </Button>
      </div>
      <Refusal reasons={reasons} />
      {isEditing && (
        <FormDialog
          open
          onOpenChange={setIsEditing}
          title="請求ファイルを差し戻す"
          fields={[{ name: "reason", label: "差し戻す理由", required: true }]}
          initial={{ reason: "架空の理由" }}
          action="差し戻すようにする"
          onSave={async (values) => {
            await change(values.reason);
            setIsEditing(false);
          }}
        />
      )}
    </li>
  );
}

type ClaimFile = AcceptedClaimFilesQuery["claimFiles"][number]["file"];
type NoticeKind = IssueSimulatedNoticeMutationVariables["kind"];

/** 審査支払機関が、受理したファイルについて、返戻や通知を出す */
function ReviewPayerSection() {
  const act = useAction();
  const thisMonth = useNow()?.slice(0, 7) ?? "";
  const [chosen, setChosen] = useState("");
  const month = chosen || thisMonth;
  const query = useData(CLAIM_FILES, { claimMonth: month }, { enabled: month !== "" });
  const [dialog, setDialog] = useState<{ kind: "返戻" | "通知"; file: ClaimFile } | null>(null);
  const [issued, setIssued] = useState<string | null>(null);
  // 労災の返戻と通知は作れない
  const files = (query.data?.claimFiles ?? [])
    .map(({ file }) => file)
    .filter(({ status, payer }) => status === "受理" && payer !== "労災");

  async function save(values: FormValues) {
    const { id } = dialog!.file;
    const receiptNumber = Number(values.receiptNumber);
    if (dialog!.kind === "返戻") {
      const reason = { category: Number(values.category), code: values.code, text: values.text };
      const claims = [{ receiptNumber, reasons: [reason] }];
      const { returnSimulatedReceipts } = await act(RETURN, { claimFileId: id, claims }, []);
      setIssued(`返戻ファイル ${returnSimulatedReceipts.fileName} を置きました。「返戻」の画面で受け取れます。`);
    } else {
      const { issueSimulatedNotice } = await act(
        ISSUE,
        {
          claimFileId: id,
          kind: values.kind as NoticeKind,
          paidAmount: textOrNull(values.paidAmount),
          changes: values.receiptNumber
            ? [
                {
                  receiptNumber,
                  itemCode: textOrNull(values.itemCode),
                  itemName: textOrNull(values.itemName),
                  pointDifference: numberOrNull(values.pointDifference) ?? 0,
                  reasonCode: textOrNull(values.reasonCode),
                  reason: textOrNull(values.reason),
                  newInsurerNumber: textOrNull(values.newInsurerNumber),
                  newSymbol: textOrNull(values.newSymbol),
                  newNumber: textOrNull(values.newNumber),
                  insurerChangedOn: textOrNull(values.insurerChangedOn),
                  hidesPatientNumber: isYes(values.hidesPatientNumber),
                },
              ]
            : [],
        },
        [],
      );
      setIssued(`通知 ${issueSimulatedNotice.fileName} を置きました。「審査支払機関の通知」の画面で受け取れます。`);
    }
    setDialog(null);
  }

  return (
    <Section
      title="審査支払機関"
      note="受理したファイルについて、返戻と通知を出します"
      actions={
        <Input
          type="month"
          aria-label="請求の年月"
          className="h-8 w-38"
          value={month}
          onChange={(event) => setChosen(event.target.value)}
        />
      }
    >
      {issued && <Notice tone="done">{issued}</Notice>}
      <Loaded query={query}>
        {() => (
          <DataTable
            rows={files.map((file) => ({ ...file, id: String(file.id), file }))}
            title={(file) => file.fileName ?? "―"}
            titleHeader="ファイル"
            empty={`${month && formatMonth(month)}の請求に、受理されたファイルはありません。`}
            columns={[
              { header: "提出先", width: "w-40", cell: (file) => file.payer },
              { header: "レセプト", width: "w-24", align: "right", cell: (file) => `${file.receiptCount ?? 0}件` },
              {
                header: "操作",
                width: "w-48",
                cell: ({ file }) => (
                  <span className="flex gap-2">
                    {(["返戻", "通知"] as const).map((kind) => (
                      <Button key={kind} variant="secondary" size="xs" onClick={() => setDialog({ kind, file })}>
                        {kind}を出す
                      </Button>
                    ))}
                  </span>
                ),
              },
            ]}
          />
        )}
      </Loaded>
      {dialog?.kind === "返戻" && (
        <FormDialog
          open
          onOpenChange={() => setDialog(null)}
          title="返戻を出す"
          fields={[
            receiptField(dialog.file, true),
            {
              name: "category",
              label: "返戻の区分",
              type: "select",
              options: [
                { value: "1", label: "原審査" },
                { value: "4", label: "再審査" },
              ],
              required: true,
              width: "half",
            },
            { name: "code", label: "事由コード", required: true, width: "half" },
            { name: "text", label: "理由", required: true },
          ]}
          initial={{ receiptNumber: "1", category: "1", code: "111", text: "架空の理由" }}
          action="出す"
          onSave={save}
        />
      )}
      {dialog?.kind === "通知" && (
        <FormDialog
          open
          wide
          onOpenChange={() => setDialog(null)}
          title="通知を出す"
          fields={[
            { name: "kind", label: "種類", type: "select", options: NOTICE_KINDS, required: true, width: "half" },
            {
              name: "paidAmount",
              label: "支払額",
              type: "number",
              unit: "円",
              required: true,
              width: "half",
              when: (v) => v.kind === "支払通知",
            },
            { ...receiptField(dialog.file, true), when: (v) => v.kind !== "支払通知" },
            { name: "itemCode", label: "項目のコード", width: "third", when: isAdjustment },
            { name: "itemName", label: "項目の名称", width: "third", when: isAdjustment },
            { name: "pointDifference", label: "増減", type: "number", unit: "点", width: "third", when: isAdjustment },
            { name: "reasonCode", label: "理由の記号", width: "third", when: isAdjustment },
            { name: "reason", label: "理由", when: isAdjustment },
            { name: "newInsurerNumber", label: "新しい保険者番号", width: "half", when: isInsurerChange },
            { name: "insurerChangedOn", label: "変わった日", type: "date", width: "half", when: isInsurerChange },
            { name: "newSymbol", label: "新しい記号", width: "half", when: isInsurerChange },
            { name: "newNumber", label: "新しい番号", width: "half", when: isInsurerChange },
            {
              name: "hidesPatientNumber",
              label: "患者番号を書かない（もとのレセプトが見つからない場面）",
              type: "check",
              when: (v) => v.kind !== "支払通知",
            },
          ]}
          initial={{ kind: "増減点連絡書", receiptNumber: "1", pointDifference: "-10", reason: "架空の理由" }}
          action="出す"
          onSave={save}
        />
      )}
    </Section>
  );
}

const NOTICE_KINDS: NoticeKind[] = ["増減点連絡書", "資格確認結果連絡書", "枝番特定結果", "受付処理結果", "支払通知"];
const isAdjustment = (v: FormValues) => v.kind === "増減点連絡書";
const isInsurerChange = (v: FormValues) => v.kind === "資格確認結果連絡書" || v.kind === "枝番特定結果";

const receiptField = ({ receiptCount }: ClaimFile, required: boolean) => ({
  name: "receiptNumber",
  label: `ファイルの何番目のレセプトか（全 ${receiptCount ?? 0} 件）`,
  type: "number" as const,
  unit: "番目",
  required,
});
