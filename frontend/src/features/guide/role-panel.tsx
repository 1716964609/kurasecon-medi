import { ArrowRightIcon, CheckIcon } from "lucide-react";
import Link from "next/link";
import { useState } from "react";
import { guideOf, openableScreen, requireArticle, ROLES, type Role, type RoleGuide } from "@/guide";
import { cn } from "@/lib/utils";
import { GuideBlock, Pairs } from "./article-body";

/** 職種の仕事。はじめての日に読むもの、ふだんの流れ、終わったあとに渡す相手、困ったときに聞く相手 */
export function RolePanel({
  role,
  onRoleChange,
  onRead,
}: {
  role: Role | undefined;
  onRoleChange: (role: Role) => void;
  onRead: (slug: string) => void;
}) {
  const guide = role && guideOf(role);
  return (
    <div className="flex flex-col gap-5">
      {/* 手引きは入力欄より手前に出るので、手前に開くブラウザの選択欄を使う */}
      <select
        aria-label="職種"
        value={role ?? ""}
        onChange={(event) => onRoleChange(event.target.value as Role)}
        className="h-9 w-full rounded-lg border border-input bg-background px-2.5 outline-none focus-visible:ring-2 focus-visible:ring-ring"
      >
        {!role && <option value="">近い職種を選ぶ</option>}
        {ROLES.map((name) => (
          <option key={name}>{name}</option>
        ))}
      </select>
      {guide ? (
        <>
          <p className="leading-relaxed">{guide.lead}</p>
          <FirstDay key={guide.role} guide={guide} onRead={onRead} />
          <GuideBlock title="ふだんの流れ">
            <Flow guide={guide} onRead={onRead} />
          </GuideBlock>
          <GuideBlock title="困ったときに聞く相手">
            <Pairs items={guide.ask.map(({ trouble, to }) => [trouble, to])} />
          </GuideBlock>
        </>
      ) : (
        <p className="text-muted-foreground">選ぶと、その職種の仕事の流れが出ます。</p>
      )}
    </div>
  );
}

function Flow({ guide, onRead }: { guide: RoleGuide; onRead: (slug: string) => void }) {
  return (
    <ol className="flex flex-col">
      {guide.flow.map(({ when, article: slug, tip }) => {
        const article = requireArticle(slug);
        const screen = openableScreen(article.screens);
        return (
          <li key={when} className="group flex gap-3">
            <span className="flex flex-none flex-col items-center pt-1.5" aria-hidden>
              <span className="size-2.5 rounded-full bg-tab-line" />
              <span className="mt-1 w-px flex-1 bg-accent group-last:hidden" />
            </span>
            <div className="flex min-w-0 flex-col gap-1 pb-5 group-last:pb-0">
              <p className="text-xs text-muted-foreground">{when}</p>
              <button
                type="button"
                onClick={() => onRead(slug)}
                className="self-start text-left font-medium text-accent-foreground underline decoration-accent decoration-2 underline-offset-4 outline-none hover:decoration-tab-line focus-visible:ring-2 focus-visible:ring-ring"
              >
                {article.title}
              </button>
              <p className="leading-relaxed">{tip}</p>
              {article.next && (
                <p className="flex items-start gap-1 text-xs leading-relaxed text-muted-foreground">
                  <ArrowRightIcon className="mt-0.75 size-3 flex-none" aria-hidden />
                  <span>このあと：{article.next.map((next) => next.to).join("、")}</span>
                </p>
              )}
              {screen && (
                <Link
                  href={screen.path}
                  className="self-start rounded-full bg-secondary px-3 py-0.5 text-xs text-secondary-foreground outline-none hover:bg-accent focus-visible:ring-2 focus-visible:ring-ring"
                >
                  「{screen.name}」を開く
                </Link>
              )}
            </div>
          </li>
        );
      })}
    </ol>
  );
}

const storageKey = (role: Role) => `guide-first-day-${role}`;

/** 読み終わったものを、このブラウザだけに覚える。覚えられなくても、使えるようにする */
function readDone(role: Role): string[] {
  try {
    return JSON.parse(localStorage.getItem(storageKey(role)) ?? "[]");
  } catch {
    return [];
  }
}

function FirstDay({ guide, onRead }: { guide: RoleGuide; onRead: (slug: string) => void }) {
  const [done, setDone] = useState(() => readDone(guide.role));
  const total = guide.first.length;
  const count = guide.first.filter(({ article }) => done.includes(article)).length;

  function mark(slug: string, isDone: boolean) {
    const next = isDone ? [...new Set([...done, slug])] : done.filter((one) => one !== slug);
    setDone(next);
    try {
      localStorage.setItem(storageKey(guide.role), JSON.stringify(next));
    } catch {
      // 覚えられない設定のブラウザでは、閉じるまでだけ持つ
    }
  }

  return (
    <details open={count < total} className="group/first rounded-lg bg-panel px-4 py-3">
      <summary className="flex cursor-pointer items-center justify-between font-bold outline-none focus-visible:underline">
        はじめての日
        <span className="text-xs font-normal text-muted-foreground">
          {count === total ? "すべて読みました" : `${count} / ${total}`}
        </span>
      </summary>
      <ol className="mt-2.5 flex flex-col gap-2">
        {guide.first.map(({ article: slug, reason }) => {
          const { title } = requireArticle(slug);
          const isDone = done.includes(slug);
          return (
            <li key={slug} className="flex items-start gap-2.5">
              <button
                type="button"
                role="checkbox"
                aria-checked={isDone}
                aria-label={`${title}を読んだ`}
                onClick={() => mark(slug, !isDone)}
                className={cn(
                  "mt-0.5 flex size-5 flex-none items-center justify-center rounded border border-input bg-background outline-none focus-visible:ring-2 focus-visible:ring-ring",
                  isDone && "border-primary bg-primary text-primary-foreground",
                )}
              >
                {isDone && <CheckIcon className="size-3.5" aria-hidden />}
              </button>
              <button
                type="button"
                onClick={() => {
                  mark(slug, true);
                  onRead(slug);
                }}
                className="text-left outline-none hover:underline focus-visible:underline"
              >
                <span className="block font-medium">{title}</span>
                <span className="block text-xs text-muted-foreground">{reason}</span>
              </button>
            </li>
          );
        })}
      </ol>
    </details>
  );
}
