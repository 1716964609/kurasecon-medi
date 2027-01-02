"use client";

import { useRouter } from "next/navigation";
import { Chips } from "@/components/chips";
import { Loaded } from "@/components/loaded";
import { Refusal } from "@/components/refusal";
import { Badge } from "@/components/ui/badge";
import { Button } from "@/components/ui/button";
import { useHintsStarted } from "@/features/hints/hint";
import { APPROVE_ALL } from "@/features/requests/confirmations";
import { RequestPanel } from "@/features/requests/request-panel";
import { useRequestRows, type RequestRow, type View } from "@/features/requests/request-rows";
import { ACCEPT } from "@/features/requests/confirmations";
import { roleOf, type Role } from "@/guide";
import { useAction } from "@/lib/query";
import { KIND_GROUPS, menuLinks, phonePatientUrl } from "@/lib/role-home";
import { useMe } from "@/lib/use-me";
import { useSubmit } from "@/lib/use-submit";
import { useUrlFilters } from "@/lib/use-url-filters";
import { showFlash } from "./flash";
import { EmptyCard, PhonePage } from "./phone-page";
import { withNow } from "./with-now";

/** スマートフォンで処理できるもの。ラベルの印刷や、診断書を書くことは、パソコンで行う */
function viewsOf(role: Role | undefined): View[] {
  switch (role) {
    case "医師":
      return ["承認待ち", "算定の確認"];
    case "臨床検査技師":
    case "診療放射線技師":
      return ["検査と照射", "受諾待ち", "取消の確認"];
    default:
      return ["受諾待ち", "取消の確認"];
  }
}

/** 職種ごとに、自分が処理するオーダーだけを出す（UC-046、UC-047、UC-048） */
export const OrdersScreen = withNow(function Orders({ today }) {
  const router = useRouter();
  const act = useAction();
  const staff = useMe()?.staff;
  const role = roleOf(staff?.occupation);
  const isDoctor = role === "医師";
  const usesHints = useHintsStarted(today);
  const { isSending, reasons, submit, clear } = useSubmit();
  const { params, setParam } = useUrlFilters();
  const query = useRequestRows(today, { usesHints, isDoctor });

  const kind = new URL(menuLinks({ role, staffId: undefined }).orders, "http://menu").searchParams.get("kind");
  const kinds = kind ? ((KIND_GROUPS as Record<string, readonly string[]>)[kind] ?? [kind]) : null;
  const mine = (query.data ?? [])
    .filter((row) => !kinds || kinds.includes(row.kind))
    .filter((row) => !isDoctor || row.doctorId === staff?.id || row.type === "手がかり");
  const views = viewsOf(role).filter((view) => view !== "算定の確認" || usesHints);
  const view = views.find((one) => one === params.get("view")) ?? views[0];
  const rows = mine
    .filter((row) => row.view === view)
    .toSorted((a, b) => Number(b.isUrgent ?? false) - Number(a.isUrgent ?? false));
  const selected = rows.find(({ id }) => id === params.get("selected"));
  const countOf = (one: View) => mine.filter((row) => row.view === one).length;
  const labels = views.map((one) => `${one} ${query.data ? countOf(one) : ""}`);

  const select = (id: string | null) => {
    clear();
    setParam("selected", id);
  };
  const process = (row: RequestRow) =>
    submit(async () => {
      if (view === "受諾待ち")
        await act(ACCEPT, { ids: row.type === "オーダー" ? [row.request.request.order.id] : [] });
      else
        await act(APPROVE_ALL, {
          orderIds: row.type === "オーダー" ? [row.request.request.order.id] : [],
          confirmationRequestIds: "confirmation" in row ? [row.confirmation.id] : [],
        });
      showFlash(`${row.patient.name} さんの${row.kind}を${view === "受諾待ち" ? "受諾" : "承認"}しました`);
      setParam("selected", null);
    });

  if (selected)
    return (
      <PhonePage title={<h1>{view}</h1>} onBack={() => select(null)}>
        <Refusal reasons={reasons} />
        <div className="flex flex-col gap-3 [&_[data-slot=button]]:min-h-11 [&_section]:rounded-xl">
          <RequestPanel
            key={selected.id}
            row={selected}
            isDoctor={isDoctor}
            isPrinted={false}
            isSending={isSending}
            today={today}
            submit={submit}
            onProcess={() => process(selected)}
            onPrint={() => undefined}
            onOpenSource={() => router.push(phonePatientUrl(selected.patient.id))}
          />
        </div>
      </PhonePage>
    );

  return (
    <PhonePage title={<h1>{isDoctor ? "承認" : "オーダー"}</h1>}>
      {views.length > 1 && (
        <Chips
          label="出すもの"
          options={labels}
          value={labels[views.indexOf(view)]}
          onChange={(label) => setParam("view", views[labels.indexOf(label)])}
        />
      )}
      <Refusal reasons={reasons} />
      <Loaded query={query}>
        {() =>
          rows.length === 0 ? (
            <EmptyCard>{view}のものはありません。</EmptyCard>
          ) : (
            rows.map((row) => (
              <article key={row.id} className="paper flex flex-col rounded-xl shadow-raised">
                <button
                  type="button"
                  className="flex flex-col gap-1 rounded-xl px-4 py-3 text-left outline-none focus-visible:ring-2 focus-visible:ring-ring active:bg-accent"
                  onClick={() => select(row.id)}
                >
                  <span className="flex w-full flex-wrap items-center gap-2">
                    <strong className="text-[1.0625rem]">{row.patient.name}</strong>
                    <span className="text-[0.8125rem] text-muted-foreground">
                      {[row.place, row.roomName].filter(Boolean).join(" ")}
                    </span>
                    <span className="ml-auto flex gap-1">
                      {row.isUrgent && <Badge variant="problem">至急</Badge>}
                      <Badge variant="secondary">{row.kind}</Badge>
                    </span>
                  </span>
                  <span className="line-clamp-2 leading-relaxed">{row.text}</span>
                  {row.date && <span className="text-xs text-muted-foreground">{row.date}</span>}
                </button>
                {(view === "承認待ち" || view === "受諾待ち") && (
                  <div className="flex gap-2.5 px-4 pb-3">
                    <Button variant="secondary" className="h-11 flex-1" onClick={() => select(row.id)}>
                      内容を見る
                    </Button>
                    <Button className="h-11 flex-1 font-bold" disabled={isSending} onClick={() => process(row)}>
                      {view === "受諾待ち" ? "受諾する" : row.status === "取消未承認" ? "取消を承認する" : "承認する"}
                    </Button>
                  </div>
                )}
              </article>
            ))
          )
        }
      </Loaded>
    </PhonePage>
  );
});
