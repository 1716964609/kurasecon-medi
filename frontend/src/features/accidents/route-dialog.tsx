"use client";

import { FormDialog, SEPARATOR, YES, type FormValues } from "@/components/form-dialog";
import { Notice } from "@/components/notice";
import { useCombinations } from "@/features/billing/accounting";
import { PATIENT_COVERAGE } from "@/features/patient/coverage";
import { textOrNull } from "@/features/settings/master-values";
import { graphql } from "@/gql";
import type { PaymentRouteInput, PreviewRouteSwitchQuery } from "@/gql/graphql";
import { formatPeriod, formatShortDate } from "@/lib/format";
import { formatYen } from "@/lib/money";
import { useAction, useData } from "@/lib/query";
import { useDebounced } from "@/lib/use-debounced";
import { REGISTER_CONSENT, toConsentInput, useFileField } from "./accident-dialogs";
import { insurerOptions, type Route, type TrafficAccident } from "./accidents";
import { consentFields } from "./forms";
import { END_REASONS, type ConsentItem } from "./types";

const DECIDE = graphql(`
  mutation DecidePaymentRoute($accidentId: Long!, $startDate: Date!, $input: PaymentRouteInput!) {
    decidePaymentRoute(accidentId: $accidentId, startDate: $startDate, input: $input) {
      accident {
        id
      }
    }
  }
`);

const SWITCH = graphql(`
  mutation SwitchPaymentRoute(
    $accidentId: Long!
    $startDate: Date!
    $input: PaymentRouteInput!
    $reason: AccidentPaymentRouteEndReason!
    $note: String
  ) {
    switchPaymentRoute(accidentId: $accidentId, startDate: $startDate, input: $input, reason: $reason, note: $note) {
      accident {
        id
      }
    }
  }
`);

const PREVIEW = graphql(`
  query PreviewRouteSwitch($accidentId: Long!, $startDate: Date!, $input: PaymentRouteInput!) {
    previewRouteSwitch(accidentId: $accidentId, startDate: $startDate, input: $input) {
      blockers
      accountings {
        date
        paidAmount
        isSettledInBatch
      }
      calendars {
        calendar {
          yearMonth
          isLocked
        }
        dates
        paidAmount
      }
      statements {
        hasRest
        statement {
          id
          periodStart
          periodEnd
        }
      }
    }
  }
`);

type Method = PaymentRouteInput["method"];

const isLumpSum = (v: FormValues) => v.method === "一括対応";
const isHealthInsurance = (v: FormValues) => v.method === "健康保険";
const isWorkers = (v: FormValues) => v.method === "労災";
const needsInsurer = (v: FormValues) => isLumpSum(v) || (isHealthInsurance(v) && v.copaymentPayer === "保険会社");
/** その支払方法で、保険会社に渡す文書 */
const documentsOf = (v: FormValues): ConsentItem[] =>
  isHealthInsurance(v) ? ["診療報酬明細書"] : ["診断書", "診療報酬明細書"];

/** 切り替えられる支払方法。確認中は決めるだけ、労災は切り替えられない */
export const canChangeRoute = ({ accident }: TrafficAccident, current: Route | undefined) =>
  accident.status === "治療中" && current !== undefined && current.route.method !== "労災";

/**
 * D27 支払方法を決める（UC-081、UC-087）、D28 支払方法を切り替える（UC-088）。
 * 今の支払方法が「確認中」なら決める、そうでなければ切り替える
 */
export function RouteDialog({
  accident: view,
  current,
  today,
  onClose,
}: {
  accident: TrafficAccident;
  current: Route;
  today: string;
  onClose: () => void;
}) {
  const act = useAction();
  const { accident, consents } = view;
  const isSwitch = current.route.method !== "確認中";
  const isAtWork = accident.workRelation === "仕事中" || accident.workRelation === "通勤中";
  const options = insurerOptions(view);
  const fileField = useFileField(accident.patientId);
  const coverage = useData(PATIENT_COVERAGE, { patientId: accident.patientId }, { enabled: isAtWork }).data;
  // 公費も一緒に使うときだけ、組合せを選ぶ。省けば、医療保険だけになる
  const combinations = useCombinations(accident.patientId, today).filter(
    (c) =>
      c.patientHealthInsuranceId !== null &&
      c.patientAccidentInsuranceId === null &&
      c.patientTrafficAccidentId === null,
  );
  const lacksConsent = (v: FormValues) =>
    needsInsurer(v) &&
    !!v.accidentInsurerId &&
    !documentsOf(v).every((item) =>
      consents.some(
        ({ consent, documents }) =>
          !consent.revokedOn &&
          consent.trafficAccidentInsurerId === Number(v.accidentInsurerId) &&
          documents.includes(item),
      ),
    );
  const methods: Method[] = isAtWork ? ["労災", "一括対応", "窓口で全額"] : ["一括対応", "窓口で全額", "健康保険"];

  const toInput = (v: FormValues): PaymentRouteInput => ({
    method: v.method as Method,
    accidentInsurerId: needsInsurer(v) && v.accidentInsurerId ? Number(v.accidentInsurerId) : null,
    coveredRange: isLumpSum(v) ? textOrNull(v.coveredRange) : null,
    explainedOn: isLumpSum(v) && v.isExplained === YES ? today : null,
    accidentInsuranceId: isWorkers(v) && v.accidentInsuranceId ? Number(v.accidentInsuranceId) : null,
    insuranceCombinationId: isHealthInsurance(v) && v.combinationId ? Number(v.combinationId) : null,
    copaymentPayer: isHealthInsurance(v) ? (v.copaymentPayer as PaymentRouteInput["copaymentPayer"]) : null,
    illnessReportOn: isHealthInsurance(v) && v.illnessReport === "提出済" ? textOrNull(v.illnessReportOn) : null,
  });

  return (
    <FormDialog
      open
      wide
      onOpenChange={onClose}
      title={isSwitch ? "支払方法を切り替える" : "支払方法を決める"}
      description={
        isSwitch
          ? `今は「${current.route.method}」です。切り替える日の前日で終え、その日から後の会計を計算し直します。`
          : "だれが、いつから診療費を払うかを登録します。健康保険を使うかどうかは、患者が決めます。"
      }
      fields={[
        {
          name: "method",
          label: "新しい支払方法",
          type: "select",
          options: methods.filter((method) => !isSwitch || method !== "労災"),
          required: true,
          width: "half",
        },
        { name: "startDate", label: "開始日", type: "date", required: true, width: "half" },
        {
          name: "reason",
          label: "切り替える理由",
          type: "select",
          options: END_REASONS,
          required: true,
          width: "half",
          when: () => isSwitch,
        },
        { name: "endNote", label: "理由の補足", maxLength: 500, width: "half", when: () => isSwitch },
        {
          name: "accidentInsuranceId",
          label: "労災保険",
          type: "select",
          options: (coverage?.patientInsurances.accidentInsurances ?? []).map(({ id, kind, injuredOn }) => ({
            value: String(id),
            label: [kind, injuredOn && formatShortDate(injuredOn)].filter(Boolean).join("　"),
          })),
          required: true,
          width: "half",
          when: isWorkers,
        },
        {
          name: "illnessReport",
          label: "第三者行為による傷病届",
          type: "select",
          options: ["未提出", "提出済"],
          required: true,
          width: "half",
          when: isHealthInsurance,
        },
        {
          name: "illnessReportOn",
          label: "届を出した日",
          type: "date",
          required: true,
          width: "half",
          when: (v) => isHealthInsurance(v) && v.illnessReport === "提出済",
        },
        {
          name: "copaymentPayer",
          label: "一部負担金を払う人",
          type: "select",
          options: ["患者", "保険会社"],
          required: true,
          width: "half",
          when: isHealthInsurance,
        },
        {
          name: "combinationId",
          label: "使う保険（省くと、医療保険だけ）",
          type: "select",
          options: combinations.map(({ id, name }) => ({ value: String(id), label: name })),
          width: "half",
          when: (v) => isHealthInsurance(v) && combinations.length > 1,
        },
        {
          name: "accidentInsurerId",
          label: "支払う保険会社",
          type: "select",
          options,
          required: true,
          width: "half",
          when: needsInsurer,
        },
        {
          name: "coveredRange",
          label: "保険会社が認めた傷病と部位",
          maxLength: 500,
          width: "half",
          when: isLumpSum,
        },
        {
          name: "isExplained",
          label: "保険会社が途中でやめることがあり、そのときは患者が払うことになると説明した",
          type: "check",
          when: isLumpSum,
        },
        ...consentFields(lacksConsent),
        fileField("署名した同意書", lacksConsent),
      ]}
      initial={{
        startDate: isSwitch ? today : current.route.startDate,
        illnessReport: "未提出",
        copaymentPayer: "患者",
        accidentInsurerId: options[0]?.value ?? "",
        coveredRange: accident.injuredSite ?? "",
        consentItems: ["診断書", "診療報酬明細書"].join(SEPARATOR),
        consentedOn: today,
        signer: "本人",
      }}
      validate={(v) => ({
        isExplained: isLumpSum(v) && v.isExplained !== YES ? "患者に説明してから登録してください。" : undefined,
        consentItems:
          lacksConsent(v) && !documentsOf(v).every((item) => v.consentItems?.split(SEPARATOR).includes(item))
            ? `${documentsOf(v).join("と")}への同意が要ります。`
            : undefined,
      })}
      note={(v) => (
        <div className="flex flex-col gap-2.5">
          <RouteNote values={v} hasInsurer={options.length > 0} lacksConsent={lacksConsent(v)} />
          {isSwitch && v.method && v.startDate && (
            <SwitchPreview accidentId={accident.id} startDate={v.startDate} input={toInput(v)} />
          )}
        </div>
      )}
      action={isSwitch ? "切り替える" : "登録"}
      onSave={async (v) => {
        if (lacksConsent(v)) await act(REGISTER_CONSENT, { accidentId: accident.id, input: toConsentInput(v) });
        const variables = { accidentId: accident.id, startDate: v.startDate, input: toInput(v) };
        await (isSwitch
          ? act(SWITCH, {
              ...variables,
              reason: v.reason as (typeof END_REASONS)[number],
              note: textOrNull(v.endNote),
            })
          : act(DECIDE, variables));
        onClose();
      }}
    />
  );
}

function RouteNote({
  values,
  hasInsurer,
  lacksConsent,
}: {
  values: FormValues;
  hasInsurer: boolean;
  lacksConsent: boolean;
}) {
  return (
    <>
      {needsInsurer(values) && !hasInsurer && (
        <Notice tone="pending">先に、支払う保険会社を事故に足してください。</Notice>
      )}
      {lacksConsent && (
        <Notice tone="pending" title="この会社に文書を渡す同意が、まだありません">
          同意書に署名してもらい、上の欄に入れてください。同意しないときは、この支払方法は選べません。
        </Notice>
      )}
      {isHealthInsurance(values) && (
        <Notice tone="info">
          レセプトの特記事項「10 第三」を、開始日の月の 1 日から付けます。自賠責の基準との差額は、患者に請求できません。
        </Notice>
      )}
      {values.method === "窓口で全額" && (
        <Notice tone="info">患者が全額を払い、あとで自分で自賠責に請求します。診断書と明細書を渡します。</Notice>
      )}
    </>
  );
}

type Preview = PreviewRouteSwitchQuery["previewRouteSwitch"];

/** 切り替える日から後の、会計と明細書（UC-088 の手順 2） */
function SwitchPreview(variables: { accidentId: number; startDate: string; input: PaymentRouteInput }) {
  const { data, error } = useData(PREVIEW, JSON.parse(useDebounced(JSON.stringify(variables))) as typeof variables);
  if (error) return <Notice tone="problem">{error.message}</Notice>;
  if (!data) return null;
  const { blockers, accountings, calendars, statements } = data.previewRouteSwitch;
  // 入力の途中の分は、上の欄と、保存を押したときに知らせる
  const refusals = blockers.filter((reason) => /入金|差額|同じです/.test(reason));
  const paid = [...accountings, ...calendars].reduce((sum, { paidAmount }) => sum + Number(paidAmount), 0);
  return (
    <>
      {refusals.map((reason) => (
        <Notice key={reason} tone="problem" title="切り替えられません">
          {reason}。
        </Notice>
      ))}
      <div className="rounded-lg bg-muted px-4 py-3">
        <p className="font-bold">計算し直す会計　{accountings.length + calendars.length} 件</p>
        <Affected accountings={accountings} calendars={calendars} />
        {paid > 0 && <p className="mt-1 text-pending">患者から {formatYen(paid)} を領収しています。</p>}
        {statements.length > 0 && (
          <p className="mt-1 text-pending">
            作ってある明細書が {statements.length} 枚あります。切り替えた後に、
            {statements.every(({ hasRest }) => hasRest)
              ? "新しい版を作ってください。"
              : "新しい版を作るか、残る日がないものを取り消してください。"}
          </p>
        )}
      </div>
    </>
  );
}

function Affected({ accountings, calendars }: Pick<Preview, "accountings" | "calendars">) {
  const lines = [
    accountings.length > 0 && `外来　${accountings.map(({ date }) => formatShortDate(date)).join("、")}`,
    ...calendars.map(({ dates, calendar }) => {
      const days = dates.toSorted();
      return `入院　${formatPeriod(days[0], days.at(-1)!)}${calendar.isLocked ? "（ロック中。外してから計算し直します）" : ""}`;
    }),
    accountings.some(({ isSettledInBatch }) => isSettledInBatch) &&
      "一括精算した会計は、一括精算を取り消してから計算し直します",
  ];
  return lines.filter((line) => line !== false).map((line) => <p key={line}>{line}</p>);
}
