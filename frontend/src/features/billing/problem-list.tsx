"use client";

import { useState } from "react";
import { Notice } from "@/components/notice";
import { Refusal } from "@/components/refusal";
import { Button } from "@/components/ui/button";
import { shortenName } from "@/features/billing/accounting";
import type { HintView } from "@/features/hints/hint";
import type { InquiryView } from "@/features/hints/inquiry";
import { AskDialog } from "@/features/hints/inquiry-dialogs";
import type { Setting } from "@/features/orders/item-search";
import { SectionValues, type ChoiceValues } from "@/features/orders/section-choice";
import { graphql } from "@/gql";
import type { ProblemFieldsFragment } from "@/gql/graphql";
import { withoutRuleNumbers } from "@/lib/api";
import { formatDateTime, formatShortDate, toLocal } from "@/lib/format";
import { useAction } from "@/lib/query";
import { useSubmit } from "@/lib/use-submit";
import { cn } from "@/lib/utils";

const DISMISS = graphql(`
  mutation DismissProblem($id: Long!, $isDismissed: Boolean!) {
    dismissAccountingProblem(id: $id, isDismissed: $isDismissed) {
      id
    }
  }
`);

const RED = "赤（確定できない）";
const BLUE = "青（要確認）";
const TONES = {
  [RED]: "problem",
  "黄（請求に問題のおそれ）": "pending",
  [BLUE]: "info",
} as const satisfies Record<ProblemFieldsFragment["severity"], string>;
const TITLES = {
  [RED]: "確定できません",
  "黄（請求に問題のおそれ）": "請求に影響するおそれがあります",
  [BLUE]: "確認してください",
} as const satisfies Record<ProblemFieldsFragment["severity"], string>;

/** 似た問題が、これより多いときにまとめる */
const MERGED_FROM = 2;
/** 同じ重さの問題が多いときに、初めに見せる数 */
const FOLDED_TO = 3;

export const isBlocking = ({ severity }: Pick<ProblemFieldsFragment, "severity">) => severity === RED;

/** 問題の報告。重い順に届く。解決済みのものは出さない（BR-151）。何日も続く同じ問題は、一つにまとめる */
export function ProblemList({
  problems,
  isReadOnly,
  hints = [],
  inquiries = [],
  canAsk,
  choosing,
}: {
  problems: ProblemFieldsFragment[];
  isReadOnly?: boolean;
  /** 診察と病棟で示した、同じ内容の手がかり。答えを並べる（FR-162） */
  hints?: HintView[];
  /** この会計で、医師に聞いたこと（UC-092） */
  inquiries?: InquiryView[];
  /** 算定ナビを使っていて、医師に聞けるか */
  canAsk?: boolean;
  /** 区分だけが決まっている依頼の項目を、ここで決めて足す（UC-043 の A3） */
  choosing?: { on: string; setting: Setting; onChoose: (procedureCode: string) => Promise<unknown> };
}) {
  const [askingId, setAskingId] = useState<number | null>(null);
  /** 一つずつに開いたものと、全部を開いた重さ */
  const [opened, setOpened] = useState<string[]>([]);
  const act = useAction();
  const { isSending, reasons, submit } = useSubmit();
  const groups = new Map<string, ProblemFieldsFragment[]>();
  for (const problem of problems) {
    if (problem.isDismissed) continue;
    const key = `${problem.severity}${problem.message}`;
    groups.set(key, [...(groups.get(key) ?? []), problem]);
  }

  const askedAbout = (message: string) => inquiries.some(({ inquiry }) => message.endsWith(inquiry.subject));
  /** 「」の中だけが違う問題。手がかりや、医師に聞いたことがあるものは、一つずつ出す */
  const similar = Map.groupBy(groups.values(), ([{ severity, message, hintKey }]) =>
    hintKey || askedAbout(message) ? `${severity}${message}` : `${severity}${message.replace(/「[^」]*」/g, "「」")}`,
  );
  const each = [...similar].flatMap(([key, same]): Row[] =>
    same.length > MERGED_FROM && !opened.includes(key)
      ? [{ key, group: same.flat(), count: same.length }]
      : same.map((group) => ({ key: `${group[0].severity}${group[0].message}`, group, count: 1 })),
  );
  /** 当てはまるかを人が決める項目は、名前だけを 1 行に集める。重いものと、聞いたことがあるものは集めない */
  const isCandidate = ({ group: [{ severity, message, hintKey }] }: Row) =>
    severity === BLUE && !hintKey && !askedAbout(message) && candidatesIn(withoutRuleNumbers(message)).length > 0;
  const candidates = each.filter(isCandidate);
  const gathers = candidates.length > 1 && !opened.includes(CANDIDATES);
  const shown: Row[] = gathers
    ? [
        ...each.filter((row) => !isCandidate(row)),
        {
          key: CANDIDATES,
          group: candidates.flatMap(({ group }) => group),
          count: 1,
          names: [
            ...new Set(
              candidates.flatMap(({ group: [{ message }] }) =>
                candidatesIn(withoutRuleNumbers(message)).map(({ name }) => name),
              ),
            ),
          ],
        },
      ]
    : each;

  /** 1 日だけの会計では、日付を繰り返さない */
  const spansDays = new Set(problems.map(({ serviceDate }) => serviceDate)).size > 1;

  async function dismiss(group: ProblemFieldsFragment[]) {
    for (const { id } of group) await act(DISMISS, { id, isDismissed: true });
  }

  return (
    <>
      <Refusal reasons={reasons} />
      {[...Map.groupBy(shown, ({ group }) => group[0].severity)].map(([severity, rows]) => {
        const isOpen = opened.includes(severity) || rows.length <= FOLDED_TO + 1;
        // 集めた行は短いので、たたんでいるときも出す
        const visible = isOpen ? rows : rows.filter(({ names }, index) => index < FOLDED_TO || names);
        return (
          <Notice
            key={severity}
            tone={TONES[severity]}
            title={rows.length > 1 ? `${TITLES[severity]}　${rows.length} 件` : TITLES[severity]}
            action={isOpen ? undefined : `ほか ${rows.length - visible.length} 件を見る`}
            onAction={() => setOpened([...opened, severity])}
          >
            <ul className="divide-y divide-current/15">
              {visible.map(({ key, group, count, names }) => {
                const { message, hintKey, id } = group[0];
                const hint = hintKey ? hints.find((view) => view.hint.hintKey === hintKey) : undefined;
                const asked = inquiries.filter(({ inquiry }) => inquiry.subject === message);
                if (names) {
                  return (
                    <li key={key} className="flex flex-wrap items-start gap-x-3 gap-y-1.5 py-2 first:pt-0.5 last:pb-0">
                      <div className="min-w-0 flex-1 basis-60">
                        <span className="font-bold">当てはまれば足すもの　{names.length} 項目</span>
                        <span className="line-clamp-2">{names.join("、")}</span>
                      </div>
                      <div className="-my-0.5 ml-auto flex flex-none gap-1">
                        <RowButton onClick={() => setOpened([...opened, CANDIDATES, severity])}>条件を見る</RowButton>
                        {!isReadOnly && (
                          <RowButton disabled={isSending} onClick={() => submit(() => dismiss(group))}>
                            どれも当てはまらない
                          </RowButton>
                        )}
                      </div>
                    </li>
                  );
                }
                const dates = [...new Set(group.map(({ serviceDate }) => serviceDate))]
                  .filter((date) => date !== null)
                  .sort();
                return (
                  <li key={key} className="flex flex-wrap items-start gap-x-3 gap-y-1.5 py-2 first:pt-0.5 last:pb-0">
                    <div className="min-w-0 flex-1 basis-60">
                      {spansDays && dates.length > 0 && (
                        <span className="mr-2 font-medium">{describeDates(dates)}</span>
                      )}
                      <Message
                        text={
                          count > 1 ? describeSimilar(withoutRuleNumbers(message), count) : withoutRuleNumbers(message)
                        }
                        choosing={choosing}
                      />
                      {hint && hint.hint.status !== "表示中" && (
                        <p className="mt-1 font-medium">{describeAnswer(hint)}</p>
                      )}
                      {asked.map((view) => (
                        <p key={view.inquiry.id} className="mt-1 font-medium">
                          {describeInquiry(view)}
                        </p>
                      ))}
                    </div>
                    <div className="-my-0.5 ml-auto flex flex-none gap-1">
                      {count > 1 ? (
                        <RowButton onClick={() => setOpened([...opened, key])}>一つずつ見る</RowButton>
                      ) : (
                        // 「医師の返事を待っています：…」は、もう聞いた問題なので、重ねて聞かない
                        canAsk &&
                        !askedAbout(message) && <RowButton onClick={() => setAskingId(id)}>医師に確認</RowButton>
                      )}
                      {/* 赤は、内容を直さないと消えない */}
                      {severity !== RED && !isReadOnly && (
                        <RowButton disabled={isSending} onClick={() => submit(() => dismiss(group))}>
                          {count > 1 ? `${count} 件とも解決済みにする` : "解決済みにする"}
                        </RowButton>
                      )}
                    </div>
                  </li>
                );
              })}
            </ul>
          </Notice>
        );
      })}
      {askingId !== null && <AskDialog problemReportId={askingId} onClose={() => setAskingId(null)} />}
    </>
  );
}

const RowButton = (props: React.ComponentProps<typeof Button>) => (
  <Button variant="ghost" size="xs" className="bg-white/80 text-inherit hover:bg-white hover:text-inherit" {...props} />
);

/** 職員が決める項目は、項目の名前と、確かめることに分けて見せる */
function Message({ text, choosing }: { text: string; choosing: Choosing }) {
  const [, requested, sectionCode] = UNDECIDED.exec(text) ?? [];
  if (requested && choosing) return <Undecided name={requested} sectionCode={sectionCode} {...choosing} />;
  const candidates = candidatesIn(text);
  if (candidates.length === 0) return <>{text}</>;
  return candidates.map(({ name, check }, index) => (
    <span key={`${name}${check}`} className={cn("block", index > 0 && "mt-1.5")}>
      <span className="font-bold">{name}</span>
      <span className="ml-2 text-xs">自動では算定していません</span>
      <span className="block">{check}</span>
    </span>
  ));
}

type Row = { key: string; group: ProblemFieldsFragment[]; count: number; names?: string[] };

/** 依頼の項目が決まっていない。測った値を入れると、項目が決まる（BR-527） */
function Undecided({
  name,
  sectionCode,
  on,
  setting,
  onChoose,
}: { name: string; sectionCode: string } & NonNullable<Choosing>) {
  const [values, setValues] = useState<ChoiceValues>({});
  const { isSending, reasons, submit } = useSubmit();
  return (
    <>
      <span className="font-bold">{name}</span>
      <span className="ml-2 text-xs">項目が決まっていないので、算定していません</span>
      <div className="mt-1.5 [&_button[role=combobox]]:bg-background [&_input]:bg-background">
        <SectionValues
          item={{ key: sectionCode, name, values }}
          sectionCode={sectionCode}
          on={on}
          setting={setting}
          hint="値を入れると、項目が決まります。"
          action={(code) => (
            <Button size="xs" disabled={isSending} onClick={() => submit(() => onChoose(code))}>
              この項目を足す
            </Button>
          )}
          onChange={setValues}
        />
      </div>
      <Refusal reasons={reasons} />
    </>
  );
}

type Choosing = React.ComponentProps<typeof ProblemList>["choosing"];

const UNDECIDED = /^会計依頼の「(.+?)」（([A-Z]\d{3}[-\d]*)）は、項目が決まらない/;
const CANDIDATE = /^「(.+?)」は、自動では算定していません。次のことを確かめて、当てはまれば足してください：(.+)$/;
const CANDIDATE_LIST = /^次の項目は、自動では算定していません。確かめて、当てはまるものを足してください：(「.+)$/;
/** 集めた行の鍵 */
const CANDIDATES = "当てはまれば足すもの";

/** 職員が決める項目の、名前と、確かめること。一つの文に、いくつも並ぶことがある */
function candidatesIn(text: string) {
  const [, name, check] = CANDIDATE.exec(text) ?? [];
  if (name) return [{ name: shortenCandidate(name), check }];
  const [, list] = CANDIDATE_LIST.exec(text) ?? [];
  return (list?.split("／「") ?? []).flatMap((part) => {
    const [, name, check] = /^「?(.+?)」(.+)$/.exec(part) ?? [];
    return name ? [{ name: shortenCandidate(name), check }] : [];
  });
}

/** 長い条件は、名前のあとに「確かめること」として出るので、名前からは省く */
const shortenCandidate = (name: string) =>
  shortenName(name, (group) => group.length <= CONDITION_LENGTH).replace(/（1日につき）/g, "");
const CONDITION_LENGTH = 24;

/** 例：検体検査「血糖」など 24 件に、診療行為のコードがありません */
const describeSimilar = (message: string, count: number) =>
  message.replace(/「[^」]*」/, (name) => `${name}など ${count} 件`);

/** 例：26/12/25、26/12/25 など 5 日 */
const describeDates = (dates: string[]) =>
  dates.length > 1 ? `${formatShortDate(dates[0])} など ${dates.length} 日` : dates.map(formatShortDate).join();

function describeAnswer({ hint, answeredByName }: HintView) {
  if (hint.status === "解消") return "記録が直され、条件を満たしました（対応済み）";
  const by = [answeredByName, hint.answeredAt && formatDateTime(toLocal(hint.answeredAt))].filter(Boolean).join("、");
  return `「${hint.answer}」と答えがありました（${by}）`;
}

function describeInquiry({ inquiry, doctorName, repliedByName, overdueDays }: InquiryView) {
  if (inquiry.status === "返事待ち") {
    const due = `${formatShortDate(inquiry.dueOn)} まで`;
    return `${doctorName}に確認中（${overdueDays > 0 ? `期限を ${overdueDays} 日過ぎています` : due}）`;
  }
  return `${repliedByName ?? doctorName}の返事：${[inquiry.answer, inquiry.reply].filter(Boolean).join("　")}`;
}
