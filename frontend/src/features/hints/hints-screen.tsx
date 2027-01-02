"use client";

import Link from "next/link";
import { useState } from "react";
import { EmptyPanel } from "@/components/layout/empty-panel";
import { DataTable } from "@/components/data-table";
import { FormDialog } from "@/components/form-dialog";
import { ActionGroup, ActionItem } from "@/components/layout/actions";
import { ListLayout, ListMenuItem } from "@/components/layout/list-layout";
import { ScreenTitle } from "@/components/layout/screen-title";
import { Loaded } from "@/components/loaded";
import { FilterSelect } from "@/components/filter-select";
import { Notice } from "@/components/notice";
import { Refusal } from "@/components/refusal";
import { Badge } from "@/components/ui/badge";
import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import { ClaimsMenu } from "@/features/claims/claims-menu";
import { withoutRuleNumbers } from "@/lib/api";
import { addDays, formatPeriod, formatShortDate } from "@/lib/format";
import { useDepartments, useDoctors } from "@/lib/masters";
import { formatNumber } from "@/lib/money";
import { useAction, useData } from "@/lib/query";
import { useNow } from "@/lib/use-now";
import { useSubmit } from "@/lib/use-submit";
import { ALL, useUrlFilters } from "@/lib/use-url-filters";
import { useHintsStarted } from "./hint";
import { ACTIVATE_HINT_RULE, STOP_HINT_RULE, useHintRules, type HintRuleView } from "./hint-rule";
import { EditHintRuleDialog } from "./hint-rule-dialog";
import { HintSettingDialog } from "./hint-setting-dialog";
import { EXCERPTS, SETTINGS, STATISTICS, type HintStatistic } from "./hint-statistic";
import { CANCEL_INQUIRY, FINISH_INQUIRY, useOpenInquiries, type InquiryView } from "./inquiry";
import { InquiryContent } from "./inquiry-content";
import { AskAgainDialog } from "./inquiry-dialogs";

const VIEWS = ["効き目", "自院の手がかり", "医師への確認"] as const;
type View = (typeof VIEWS)[number];

/** 集計の初めの期間 */
const DEFAULT_DAYS = 30;
const SCOPES = ["外来", "入院"];

/** S44 算定ナビ（UC-092、UC-094、UC-095） */
export function HintsScreen() {
  const now = useNow();
  return now && <Hints today={now.slice(0, 10)} />;
}

function Hints({ today }: { today: string }) {
  const { params, setParam } = useUrlFilters();
  const view = VIEWS.find((v) => v === params.get("view")) ?? VIEWS[0];
  const isStarted = useHintsStarted(today);
  const inquiries = useOpenInquiries().data?.calculationInquiries;
  const rules = useHintRules().data?.institutionHintRules;
  const counts: Record<View, number | undefined> = {
    効き目: undefined,
    自院の手がかり: rules?.filter(({ rule }) => rule.status === "下書き").length,
    医師への確認: inquiries?.length,
  };
  const props = {
    today,
    selectedId: params.get("selected"),
    onSelect: (id: string | null) => setParam("selected", id),
    menu: (
      <>
        <ClaimsMenu current="算定ナビ" />
        {VIEWS.map((label) => (
          <ListMenuItem
            key={label}
            label={label}
            count={counts[label]}
            selected={view === label}
            onSelect={() => setParam("view", label)}
          />
        ))}
      </>
    ),
    notice: !isStarted && (
      <Notice tone="info" className="mb-4" title="算定ナビは、まだ使っていません">
        「設定」の「施設」で、使い始める日を入れると、診察の画面に手がかりが出ます。
      </Notice>
    ),
  };
  if (view === "自院の手がかり") return <Rules {...props} />;
  if (view === "医師への確認") return <Inquiries {...props} />;
  return <Statistics {...props} />;
}

type ViewProps = {
  today: string;
  selectedId: string | null;
  onSelect: (id: string | null) => void;
  menu: React.ReactNode;
  notice: React.ReactNode;
};

const Placeholder = ({ children }: { children: React.ReactNode }) => (
  <p className="px-1 text-muted-foreground">{children}</p>
);

/** 手がかりごとの効き目。医師の名前では並べない（BR-428） */
function Statistics({ today, selectedId, onSelect, menu, notice }: ViewProps) {
  const { params, setParam } = useUrlFilters();
  const from = params.get("from") ?? addDays(today, -DEFAULT_DAYS);
  const to = params.get("to") ?? today;
  const department = params.get("department") ?? ALL;
  const scope = params.get("scope") ?? ALL;
  const departments = useDepartments(to);
  const query = useData(STATISTICS, {
    from,
    to,
    departmentId: department === ALL ? null : Number(department),
    isInpatient: scope === ALL ? null : scope === SCOPES[1],
  });
  const rows = (query.data?.calculationHintStatistics ?? []).map((row) => ({
    ...row,
    id: `${row.procedureCode}-${row.kind}`,
  }));
  const selected = rows.find(({ id }) => id === selectedId);

  return (
    <ListLayout
      title="レセプト"
      panelLabel="選んだ手がかり"
      menu={menu}
      filters={
        <>
          <FilterSelect
            label="診療科"
            value={department}
            options={departments}
            onChange={(value) => setParam("department", value)}
          />
          <FilterSelect label="入外" value={scope} options={SCOPES} onChange={(value) => setParam("scope", value)} />
        </>
      }
      panel={
        selected ? (
          <StatisticPanel key={selected.id} row={selected} from={from} to={to} />
        ) : (
          <EmptyPanel>一覧から手がかりを選ぶと、ここに答えの内訳が出ます。</EmptyPanel>
        )
      }
    >
      <ScreenTitle title="手がかりの効き目" note={formatPeriod(from, to)}>
        {(
          [
            ["from", "この日から", from],
            ["to", "この日まで", to],
          ] as const
        ).map(([name, label, value]) => (
          <Input
            key={name}
            type="date"
            aria-label={label}
            className="w-38"
            value={value}
            onChange={(event) => event.target.value && setParam(name, event.target.value)}
          />
        ))}
      </ScreenTitle>
      {notice}
      <Loaded query={query}>
        {() => (
          <DataTable
            rows={rows}
            title={({ itemName }) => itemName}
            titleHeader="項目"
            detail={({ kind }) => kind}
            selectedId={selected?.id}
            onSelect={onSelect}
            empty="この期間に示した手がかりはありません。"
            columns={[
              { header: "示した", width: "w-20", align: "right", cell: ({ shown }) => `${shown}件` },
              {
                header: "解消",
                width: "w-28",
                align: "right",
                cell: ({ resolved, shown }) => `${resolved}件（${percent(resolved, shown)}）`,
              },
              {
                header: "手がかりの後に算定した点数",
                width: "w-32",
                align: "right",
                wrap: true,
                cell: ({ confirmedPoints }) => `${formatNumber(confirmedPoints)}点`,
              },
              {
                header: "状態",
                width: "w-28",
                cell: ({ needsReview, setting }) =>
                  setting?.isEnabled === false ? (
                    <Badge variant="outline">止めている</Badge>
                  ) : needsReview ? (
                    <Badge variant="pending">見直す</Badge>
                  ) : (
                    <Badge variant="done">使用中</Badge>
                  ),
              },
            ]}
          />
        )}
      </Loaded>
      <StoppedSettings />
    </ListLayout>
  );
}

const percent = (part: number, whole: number) => `${whole === 0 ? 0 : Math.round((part / whole) * 100)}%`;

function StatisticPanel({ row, from, to }: { row: HintStatistic; from: string; to: string }) {
  const [isEditing, setIsEditing] = useState(false);
  const { procedureCode, kind, itemName, setting } = row;
  const excerpts =
    useData(EXCERPTS, { procedureCode, kind, from, to }, { enabled: row.alreadyWritten > 0 }).data?.hintExcerpts ?? [];
  const answers = [
    ["解消した", row.resolved],
    ["行っていない", row.notDone],
    ["当てはまらない", row.notApplicable],
    ["書いてある", row.alreadyWritten],
    ["このまま進める", row.proceeded],
  ] as const;
  return (
    <>
      <div className="px-1 pb-1.5">
        <h2 className="text-lg font-bold">{itemName}</h2>
        <p className="text-xs text-muted-foreground">{kind}</p>
      </div>
      <dl className="grid grid-cols-[1fr_auto_3.5rem] gap-y-1 px-1">
        {answers.map(([label, count]) => (
          <div key={label} className="contents">
            <dt className="text-muted-foreground">{label}</dt>
            <dd className="text-right">{count}件</dd>
            <dd className="text-right text-muted-foreground">{percent(count, row.shown)}</dd>
          </div>
        ))}
      </dl>
      {row.needsReview && (
        <Notice tone="pending" title="見直してください">
          直されることが少ないか、「書いてある」が多い手がかりです。語句を足すか、止めてください。
        </Notice>
      )}
      {setting && <Notice tone="info">{`いまの調整：${setting.reason}`}</Notice>}
      {excerpts.length > 0 && (
        <section aria-label="書いてあると答えられた記録" className="flex flex-col gap-1.5">
          <h3 className="px-1 text-[0.8125rem] font-bold">「書いてある」と答えられた記録</h3>
          {excerpts.map(({ serviceDate, text }, index) => (
            <p key={index} className="rounded-lg bg-paper px-3 py-2 text-[0.8125rem]">
              <span className="block text-xs text-muted-foreground">{formatShortDate(serviceDate)}</span>
              {text}
            </p>
          ))}
        </section>
      )}
      <ActionGroup>
        <ActionItem onClick={() => setIsEditing(true)}>知らせ方を直す</ActionItem>
      </ActionGroup>
      {isEditing && (
        <HintSettingDialog
          target={{ procedureCode, kind, itemName }}
          setting={setting}
          onClose={() => setIsEditing(false)}
        />
      )}
    </>
  );
}

/** 止めたものと、コードが廃止された調整。ここから戻せる（UC-095 の A1、A2） */
function StoppedSettings() {
  const [openId, setOpenId] = useState<number | null>(null);
  const rows = (useData(SETTINGS, {}).data?.hintSettings ?? []).filter(
    ({ setting, isAbolished }) => !setting.isEnabled || isAbolished,
  );
  const opened = rows.find(({ setting }) => setting.id === openId);
  if (rows.length === 0) return null;
  return (
    <section aria-label="止めた手がかり" className="mt-8">
      <h2 className="mb-2 text-[0.9375rem] font-bold">止めた手がかり</h2>
      <ul className="divide-y border-y">
        {rows.map(({ setting, itemName, changedByName, isAbolished }) => (
          <li key={setting.id} className="flex items-center gap-3 py-2">
            <span className="font-medium">{itemName}</span>
            <span className="text-xs text-muted-foreground">
              {setting.kind}　{setting.reason}　{changedByName}　{formatShortDate(setting.validFrom)} から
            </span>
            {isAbolished && <Badge variant="pending">コードが廃止された</Badge>}
            <Button variant="ghost" size="xs" className="ml-auto text-info" onClick={() => setOpenId(setting.id)}>
              直す
            </Button>
          </li>
        ))}
      </ul>
      {opened && (
        <HintSettingDialog
          target={{ ...opened.setting, itemName: opened.itemName }}
          setting={opened.setting}
          onClose={() => setOpenId(null)}
        />
      )}
    </section>
  );
}

const RULE_VARIANT = { 下書き: "pending", 有効: "done", 停止: "outline" } as const;

function Rules({ today, selectedId, onSelect, menu, notice }: ViewProps) {
  const query = useHintRules();
  const rows = (query.data?.institutionHintRules ?? []).map((row) => ({ ...row, id: String(row.rule.id) }));
  const selected = rows.find(({ id }) => id === selectedId);
  return (
    <ListLayout
      title="レセプト"
      panelLabel="選んだ手がかり"
      menu={menu}
      panel={
        selected ? (
          <RulePanel key={selected.id} view={selected} today={today} />
        ) : (
          <Placeholder>一覧から選ぶと、ここに操作が出ます。</Placeholder>
        )
      }
    >
      <ScreenTitle title="自院の手がかり" note={query.data && `${rows.length}件`} />
      {notice}
      <Loaded query={query}>
        {() => (
          <DataTable
            rows={rows}
            title={({ itemName, rule }) => itemName ?? rule.message}
            titleHeader="項目"
            detail={({ origin }) => origin}
            selectedId={selected?.id}
            onSelect={onSelect}
            empty="まだありません。「返戻」か「審査の通知」で 1 件を選び、「次から知らせる」を押すと作れます。"
            columns={[
              { header: "知らせる文", width: "w-2/5", wrap: true, cell: ({ rule }) => rule.message },
              { header: "職種", width: "w-20", cell: ({ rule }) => rule.responsibleRole },
              {
                header: "期間",
                width: "w-32",
                wrap: true,
                cell: ({ rule }) => (rule.validFrom ? formatPeriod(rule.validFrom, rule.stoppedOn) : "―"),
              },
              {
                header: "状態",
                width: "w-22",
                cell: ({ rule }) => <Badge variant={RULE_VARIANT[rule.status]}>{rule.status}</Badge>,
              },
            ]}
          />
        )}
      </Loaded>
    </ListLayout>
  );
}

function RulePanel({ view, today }: { view: HintRuleView; today: string }) {
  const act = useAction();
  const doctors = useDoctors(today);
  const [dialog, setDialog] = useState<"直す" | "使う" | "止める" | null>(null);
  const close = () => setDialog(null);
  const { rule, itemName, origin, checkedByName, registeredByName } = view;
  return (
    <>
      <div className="px-1 pb-1.5">
        <h2 className="text-lg font-bold">{itemName ?? "自院の手がかり"}</h2>
        <p className="text-xs text-muted-foreground">
          {origin}
          <br />
          登録　{registeredByName}
          {checkedByName && `　確かめた医師　${checkedByName}`}
        </p>
      </div>
      <Notice tone="info">{rule.message}</Notice>
      <p className="rounded-lg bg-background px-3.5 py-2.5 text-[0.8125rem] whitespace-pre-wrap">{rule.requirement}</p>
      {rule.stopReason && <p className="px-1 text-xs text-muted-foreground">止めた理由　{rule.stopReason}</p>}
      <ActionGroup hidden={rule.status === "停止"}>
        {rule.status === "下書き" && (
          <>
            <ActionItem onClick={() => setDialog("使う")}>使い始める</ActionItem>
            <ActionItem onClick={() => setDialog("直す")}>下書きを直す</ActionItem>
          </>
        )}
        <ActionItem onClick={() => setDialog("止める")}>止める</ActionItem>
      </ActionGroup>
      {rule.status === "有効" && (
        <p className="px-1 text-xs text-muted-foreground">条件と文を変えるときは、止めてから、新しく作ってください。</p>
      )}
      {dialog === "直す" && <EditHintRuleDialog view={view} onClose={close} />}
      {dialog === "使う" && (
        <FormDialog
          open
          onOpenChange={close}
          title="使い始める"
          description="医師が内容を確かめてから使います。"
          fields={[
            { name: "checkedBy", label: "内容を確かめた医師", type: "search", options: doctors, required: true },
            { name: "validFrom", label: "知らせ始める日", type: "date", required: true },
          ]}
          initial={{ validFrom: today }}
          action="使い始める"
          onSave={async ({ checkedBy, validFrom }) => {
            await act(ACTIVATE_HINT_RULE, { id: rule.id, checkedBy: Number(checkedBy), validFrom });
            close();
          }}
        />
      )}
      {dialog === "止める" && (
        <FormDialog
          open
          onOpenChange={close}
          title="手がかりを止める"
          description="明日から示しません。これまでに示した記録は残ります。"
          fields={[{ name: "reason", label: "止める理由", required: true, maxLength: 500 }]}
          action="止める"
          onSave={async ({ reason }) => {
            await act(STOP_HINT_RULE, { id: rule.id, reason });
            close();
          }}
        />
      )}
    </>
  );
}

/** 返事を待っているものと、返事があったもの（FR-166） */
function Inquiries({ selectedId, onSelect, menu, notice }: ViewProps) {
  const query = useOpenInquiries();
  const rows = (query.data?.calculationInquiries ?? []).map((row) => ({ ...row, id: String(row.inquiry.id) }));
  const selected = rows.find(({ id }) => id === selectedId);
  return (
    <ListLayout
      title="レセプト"
      panelLabel="選んだ確認"
      menu={menu}
      panel={
        selected ? (
          <InquiryPanel key={selected.id} view={selected} />
        ) : (
          <Placeholder>一覧から選ぶと、ここに質問と返事が出ます。</Placeholder>
        )
      }
    >
      <ScreenTitle title="医師への確認" note={query.data && `${rows.length}件`} />
      {notice}
      <Loaded query={query}>
        {() => (
          <DataTable
            rows={rows}
            title={({ patient }) => patient.name}
            titleHeader="患者"
            detail={({ patient, inquiry }) =>
              `${patient.patientNumber}　${formatShortDate(inquiry.serviceDate)} の診療`
            }
            selectedId={selected?.id}
            onSelect={onSelect}
            empty="返事を待っている確認はありません。"
            columns={[
              {
                header: "内容",
                width: "w-2/5",
                wrap: true,
                cell: ({ inquiry }) => withoutRuleNumbers(inquiry.subject),
              },
              { header: "医師", width: "w-28", cell: ({ doctorName }) => doctorName },
              {
                header: "期限",
                width: "w-32",
                wrap: true,
                cell: ({ inquiry, overdueDays }) =>
                  inquiry.status === "返事待ち" && overdueDays > 0 ? (
                    <strong className="text-problem">{overdueDays} 日過ぎている</strong>
                  ) : (
                    formatShortDate(inquiry.dueOn)
                  ),
              },
              {
                header: "状態",
                width: "w-24",
                cell: ({ inquiry }) => (
                  <Badge variant={inquiry.status === "返事あり" ? "accent" : "pending"}>{inquiry.status}</Badge>
                ),
              },
            ]}
          />
        )}
      </Loaded>
    </ListLayout>
  );
}

function InquiryPanel({ view }: { view: InquiryView }) {
  const act = useAction();
  const { isSending, reasons, submit } = useSubmit();
  const [isAsking, setIsAsking] = useState(false);
  const { inquiry, patient, sessionId, hospitalizationId } = view;
  const { id } = inquiry;
  const isWaiting = inquiry.status === "返事待ち";
  const accounting =
    sessionId !== null
      ? `/billing/outpatient/${sessionId}`
      : `/billing/inpatient/${hospitalizationId}/${inquiry.serviceDate.slice(0, 7)}`;
  return (
    <>
      <h2 className="px-1 text-lg font-bold">{patient.name}</h2>
      <InquiryContent view={view} />
      <Refusal reasons={reasons} />
      <ActionGroup>
        {!isWaiting && (
          <ActionItem disabled={isSending} onClick={() => submit(() => act(FINISH_INQUIRY, { id }))}>
            会計を直したので、完了にする
          </ActionItem>
        )}
        <ActionItem onClick={() => setIsAsking(true)}>
          {isWaiting ? "送り直す、別の医師に聞く" : "もう一度聞く"}
        </ActionItem>
        {isWaiting && (
          <ActionItem disabled={isSending} onClick={() => submit(() => act(CANCEL_INQUIRY, { id }))}>
            取り消す
          </ActionItem>
        )}
      </ActionGroup>
      <Link href={accounting} className="px-1 text-info underline-offset-4 hover:underline">
        会計を開く
      </Link>
      {isAsking && <AskAgainDialog view={view} onClose={() => setIsAsking(false)} />}
    </>
  );
}
