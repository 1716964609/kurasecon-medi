import { ArrowLeftIcon, ExternalLinkIcon, GripHorizontalIcon, MinusIcon, SquareIcon, XIcon } from "lucide-react";
import { usePathname } from "next/navigation";
import { useEffect, useRef, useState } from "react";
import { Button } from "@/components/ui/button";
import { articleOf, helpUrl, type Role } from "@/guide";
import { cn } from "@/lib/utils";
import { ArticleBody } from "./article-body";
import { AskPanel } from "./ask-panel";
import { RolePanel } from "./role-panel";
import { ScreenPanel } from "./screen-panel";
import { useAsking } from "./use-asking";
import { useDragging } from "./use-dragging";

const TABS = ["この画面", "わたしの仕事", "AI に聞く"] as const;

/** D40 手引き。仕事の画面の上に浮かべ、つかんで動かせる。重ねた入力欄（ダイアログ）よりも手前に出す */
export function GuideWindow({ ownRole, onClose }: { ownRole: Role | undefined; onClose: () => void }) {
  const pathname = usePathname();
  const { windowRef, position, handle } = useDragging();
  const [tab, setTab] = useState<(typeof TABS)[number]>("この画面");
  const [role, setRole] = useState(ownRole);
  const [isSmall, setIsSmall] = useState(false);
  /** 読んでいる説明。後ろのものほど新しい */
  const [reading, setReading] = useState<string[]>([]);
  const asking = useAsking({ pathname, role });
  const body = useRef<HTMLDivElement>(null);

  const article = reading.length > 0 ? articleOf(reading[reading.length - 1]) : undefined;
  const read = (slug: string) => setReading([...reading, slug]);

  // 違う説明を開いたら、上から読めるようにする
  useEffect(() => {
    body.current?.scrollTo({ top: 0 });
  }, [reading, tab]);

  return (
    <div
      ref={windowRef}
      role="complementary"
      aria-label="手引き"
      style={position ?? undefined}
      className={cn(
        "fixed z-60 flex w-92 flex-col overflow-hidden rounded-xl bg-popover text-sm text-popover-foreground ring-1 ring-primary/30 transition-none duration-150 animate-in fade-in-0 motion-reduce:animate-none",
        // 初めは右の操作欄の隣に置く。診察では、今日の診療録を隠さないように左に置く
        !position && (pathname.startsWith("/sessions/") ? "bottom-5 left-20" : "right-62 bottom-5"),
        // 入力欄が中央に開いている間は、重ならないように右端へ寄せる
        !position &&
          "[body:has([data-slot=dialog-content])_&]:right-3 [body:has([data-slot=dialog-content])_&]:left-auto",
        !isSmall && "h-[min(38rem,calc(100dvh-2.5rem))]",
      )}
    >
      <header className="flex flex-none items-center gap-1 bg-primary py-1.5 pr-2 pl-1.5 text-primary-foreground">
        <button
          type="button"
          aria-label="手引きを動かす"
          title="つかんで動かす"
          className="flex h-8 flex-1 cursor-grab touch-none items-center gap-2 rounded-md px-2 text-left outline-none focus-visible:ring-2 focus-visible:ring-primary-foreground/70 active:cursor-grabbing"
          {...handle}
        >
          <GripHorizontalIcon className="size-4 opacity-70" aria-hidden />
          <span className="font-bold">手引き</span>
        </button>
        <HeaderButton label={isSmall ? "広げる" : "たたむ"} onClick={() => setIsSmall(!isSmall)}>
          {isSmall ? <SquareIcon className="size-3.5" /> : <MinusIcon className="size-4" />}
        </HeaderButton>
        <HeaderButton label="手引きを閉じる" onClick={onClose}>
          <XIcon className="size-4" />
        </HeaderButton>
      </header>

      {!isSmall && (
        <>
          <div role="tablist" aria-label="手引きの内容" className="flex flex-none border-b px-3">
            {TABS.map((name) => (
              <button
                key={name}
                type="button"
                role="tab"
                aria-selected={name === tab}
                onClick={() => {
                  setTab(name);
                  setReading([]);
                }}
                className={cn(
                  "h-10 border-b-2 border-transparent px-3 outline-none hover:text-accent-foreground focus-visible:bg-secondary",
                  name === tab && "border-tab-line font-bold text-accent-foreground",
                )}
              >
                {name}
              </button>
            ))}
          </div>

          <div ref={body} className="flex-1 overflow-y-auto overscroll-contain px-5 py-4">
            {article ? (
              <>
                <Button
                  variant="ghost"
                  size="sm"
                  className="mb-2 -ml-2.5"
                  onClick={() => setReading(reading.slice(0, -1))}
                >
                  <ArrowLeftIcon aria-hidden />
                  戻る
                </Button>
                <h2 className="mb-3 font-heading text-lg leading-snug font-semibold">{article.title}</h2>
                <ArticleBody article={article} />
              </>
            ) : tab === "この画面" ? (
              <ScreenPanel pathname={pathname} role={role} onRead={read} onAsk={() => setTab("AI に聞く")} />
            ) : tab === "わたしの仕事" ? (
              <RolePanel role={role} onRoleChange={setRole} onRead={read} />
            ) : (
              <AskPanel asking={asking} role={role} pathname={pathname} onRead={read} />
            )}
          </div>

          <footer className="flex flex-none items-center gap-3 border-t bg-muted px-5 py-2.5 text-xs text-muted-foreground">
            <p className="flex-1">院内の決まりがあるときは、そちらを優先してください。</p>
            <a
              href={article ? helpUrl(article.slug) : "/help"}
              target="_blank"
              className="flex flex-none items-center gap-1 font-medium text-accent-foreground underline-offset-3 outline-none hover:underline focus-visible:underline"
            >
              ヘルプセンター
              <ExternalLinkIcon className="size-3.5" aria-hidden />
            </a>
          </footer>
        </>
      )}
    </div>
  );
}

function HeaderButton({ label, onClick, children }: { label: string; onClick: () => void; children: React.ReactNode }) {
  return (
    <button
      type="button"
      aria-label={label}
      title={label}
      onClick={onClick}
      className="flex size-8 items-center justify-center rounded-md outline-none hover:bg-primary-foreground/15 focus-visible:ring-2 focus-visible:ring-primary-foreground/70"
    >
      {children}
    </button>
  );
}
