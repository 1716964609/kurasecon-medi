"use client";

import { useRouter } from "next/navigation";
import { useState } from "react";
import { DataTable } from "@/components/data-table";
import { FilterSelect } from "@/components/filter-select";
import { OptionSelect } from "@/components/form";
import { FormDialog } from "@/components/form-dialog";
import { ActionGroup, ActionItem } from "@/components/layout/actions";
import { ListLayout, ListMenuItem } from "@/components/layout/list-layout";
import { ScreenTitle } from "@/components/layout/screen-title";
import { Notice } from "@/components/notice";
import { Badge } from "@/components/ui/badge";
import { Input } from "@/components/ui/input";
import { useFakeStore } from "@/fake/store";
import { PAYERS, type Claim } from "@/fake/types";
import { addMonths, formatMonth, formatShortDate } from "@/lib/format";
import { formatNumber } from "@/lib/money";
import { matchesSearch } from "@/lib/search";
import { ALL, useUrlFilters } from "@/lib/use-url-filters";
import { AccidentDialog } from "./accident-dialog";
import { checkClaim, isHeld } from "./check-claim";
import { ClaimPreview } from "./claim-preview";
import { ClaimsMenu } from "./claims-menu";

const VIEWS = ["すべて", "点検が必要", "保留中"] as const;

/** S22 レセプト一覧（UC-068、UC-070、UC-072） */
export function ClaimsScreen() {
  const { data, update } = useFakeStore();
  const router = useRouter();
  const { params, setParam } = useUrlFilters();
  const [keyword, setKeyword] = useState("");
  const [dialog, setDialog] = useState<"プレビュー" | "労災" | "解除" | null>(null);

  const months = [...new Set(data.claims.map((c) => c.billingMonth))].sort().reverse();
  const month = params.get("month") ?? data.now.slice(0, 7);
  const view = VIEWS.find((v) => v === params.get("view")) ?? VIEWS[0];
  const payer = params.get("payer") ?? ALL;
  const scope = params.get("scope") ?? ALL;
  const patientOf = (claim: Claim) => data.patients.find((p) => p.id === claim.patientId)!;

  const candidates = data.claims
    .filter((c) => c.billingMonth === month)
    .filter((c) => payer === ALL || c.payer === payer)
    .filter((c) => scope === ALL || c.scope === scope)
    .filter((c) => matchesSearch(keyword, patientOf(c).patientNumber, patientOf(c).name, patientOf(c).kana))
    .map((claim) => ({ ...claim, problems: checkClaim(data, claim) }));
  const isIn = (claim: (typeof candidates)[number], name: (typeof VIEWS)[number]) =>
    name === "すべて" || (name === "保留中" ? isHeld(claim) : claim.problems.length > 0 && !isHeld(claim));
  const rows = candidates.filter((c) => isIn(c, view));
  const selected = candidates.find((c) => c.id === params.get("selected"));

  function change(claim: Claim, values: Partial<Claim>) {
    update((d) => ({ claims: d.claims.map((c) => (c.id === claim.id ? { ...c, ...values } : c)) }));
  }

  return (
    <ListLayout
      title="レセプト"
      panelLabel="選んだレセプト"
      menu={
        <>
          <ClaimsMenu current="レセプト一覧" />
          {VIEWS.map((label) => (
            <ListMenuItem
              key={label}
              label={label}
              count={candidates.filter((c) => isIn(c, label)).length}
              selected={view === label}
              onSelect={() => setParam("view", label)}
            />
          ))}
        </>
      }
      filters={
        <>
          <Input
            type="search"
            aria-label="患者を探す"
            placeholder="患者番号、氏名"
            className="bg-background"
            value={keyword}
            onChange={(event) => setKeyword(event.target.value)}
          />
          <OptionSelect
            id="billing-month"
            label="請求年月"
            value={formatMonth(month)}
            options={months.map(formatMonth)}
            className="bg-background"
            onChange={(value) =>
              setParam(
                "month",
                months.find((m) => formatMonth(m) === value)!,
              )
            }
          />
          <FilterSelect label="提出先" value={payer} options={PAYERS} onChange={(value) => setParam("payer", value)} />
          <FilterSelect
            label="入外"
            value={scope}
            options={["外来", "入院"]}
            onChange={(value) => setParam("scope", value)}
          />
        </>
      }
      panel={
        selected ? (
          <>
            <div className="px-1 pb-1.5">
              <h2 className="text-lg font-bold">{patientOf(selected).name}</h2>
              <p className="text-xs text-muted-foreground">
                {patientOf(selected).patientNumber}
                <br />
                {formatMonth(selected.month)}診療　{selected.scope}　{selected.insurance}
              </p>
            </div>
            {selected.status === "システム保留" && (
              <Notice tone="problem" title="保険が変わりました">
                保険を確かめてから、保留を解除してください。
              </Notice>
            )}
            {selected.problems.map((problem) => (
              <Notice key={problem.type} tone={problem.isBlocking ? "problem" : "pending"} title={problem.type}>
                {problem.message}
              </Notice>
            ))}
            <ActionGroup>
              <ActionItem onClick={() => setDialog("プレビュー")}>プレビュー</ActionItem>
              {selected.payer === "労災" && <ActionItem onClick={() => setDialog("労災")}>労災の当月の情報</ActionItem>}
              {isHeld(selected) ? (
                <ActionItem onClick={() => setDialog("解除")}>保留を解除</ActionItem>
              ) : (
                <ActionItem onClick={() => change(selected, { status: "請求保留" })}>保留にする</ActionItem>
              )}
            </ActionGroup>
            <ActionGroup>
              <ActionItem onClick={() => router.push(`/patients/${selected.patientId}/diseases`)}>
                傷病名を直す
              </ActionItem>
              <ActionItem onClick={() => router.push(`/patients/${selected.patientId}/billing`)}>会計を直す</ActionItem>
              <ActionItem onClick={() => router.push(`/patients/${selected.patientId}/profile`)}>保険を直す</ActionItem>
            </ActionGroup>
          </>
        ) : (
          <p className="px-1 text-muted-foreground">一覧からレセプトを選ぶと、ここに操作が出ます。</p>
        )
      }
    >
      <ScreenTitle
        title={`${formatMonth(month)}の請求`}
        note={`${rows.length}件　締切は ${formatShortDate(`${month}-10`)}。週末でも延びません`}
      />
      <DataTable
        rows={rows}
        title={(c) => patientOf(c).name}
        titleHeader="患者"
        detail={(c) => patientOf(c).patientNumber}
        selectedId={selected?.id}
        onSelect={(id) => setParam("selected", id)}
        empty="この条件に合うレセプトはありません。"
        columns={[
          { header: "診療月", width: "w-26", cell: (c) => formatMonth(c.month) },
          { header: "入外", width: "w-14", cell: (c) => c.scope },
          { header: "保険", width: "w-32", cell: (c) => c.insurance },
          { header: "日数", width: "w-14", align: "right", cell: (c) => c.actualDays },
          { header: "点数", width: "w-20", align: "right", cell: (c) => formatNumber(c.totalPoints) },
          {
            header: "状態",
            width: "w-32",
            cell: (c) =>
              isHeld(c) ? (
                <Badge variant="outline">{c.status}</Badge>
              ) : c.problems.length > 0 ? (
                <Badge variant={c.problems.some((p) => p.isBlocking) ? "problem" : "pending"}>
                  {c.problems[0].type}
                </Badge>
              ) : (
                <Badge variant="done">問題なし</Badge>
              ),
          },
        ]}
      />
      {selected && dialog === "プレビュー" && <ClaimPreview claim={selected} onClose={() => setDialog(null)} />}
      {selected && dialog === "労災" && <AccidentDialog claim={selected} onClose={() => setDialog(null)} />}
      {selected && dialog === "解除" && (
        <FormDialog
          open
          onOpenChange={(open) => !open && setDialog(null)}
          title="保留を解除"
          description="どの月の請求に入れるかを選びます。"
          fields={[{ name: "billingMonth", label: "請求年月", type: "month", required: true }]}
          initial={{ billingMonth: month }}
          validate={({ billingMonth }) => ({
            billingMonth:
              billingMonth < addMonths(`${selected.month}-01`, 1).slice(0, 7)
                ? "診療月の次の月からしか請求できません。"
                : undefined,
          })}
          action="解除する"
          onSave={({ billingMonth }) => {
            change(selected, { status: "保留解除", billingMonth });
            setDialog(null);
          }}
        />
      )}
    </ListLayout>
  );
}
