import { cn } from "@/lib/utils";

/**
 * 伝票。処方箋や検査依頼票のように、上に名前と患者を書き、下を罫線で区切る。
 * 中には SlipPart を、人が考える順（何を、どうやって、いつ）に並べる
 */
export function Slip({ name, head, children }: { name: string; head?: React.ReactNode; children: React.ReactNode }) {
  return (
    <div className="flex-none rounded-xs border-2 border-stone/55 bg-background shadow-raised">
      <p className="border-b border-rule py-2 text-center font-heading text-lg font-semibold tracking-[0.35em] indent-[0.35em]">
        {name}
      </p>
      {head && <div className="flex flex-wrap border-b border-rule text-xs">{head}</div>}
      <div className="divide-y divide-rule">{children}</div>
    </div>
  );
}

/** 伝票の上の、印刷してある欄 */
export function SlipCell({
  label,
  className,
  children,
}: {
  label: string;
  className?: string;
  children: React.ReactNode;
}) {
  return (
    <p className={cn("flex items-baseline gap-2 border-rule px-3 py-1.5 not-last:border-r", className)}>
      <span className="text-muted-foreground">{label}</span>
      <span className="text-sm font-medium">{children}</span>
    </p>
  );
}

/** 伝票の 1 区切り。左に見出しのますを置く */
export function SlipPart({
  label,
  note,
  children,
}: {
  label: React.ReactNode;
  note?: React.ReactNode;
  children: React.ReactNode;
}) {
  return (
    <section className="grid grid-cols-[5.5rem_minmax(0,1fr)]">
      <div className="border-r border-rule bg-muted px-2.5 py-3">
        <h3 className="text-[0.8125rem] leading-snug font-bold">{label}</h3>
        {note}
      </div>
      <div className="min-w-0 p-3">{children}</div>
    </section>
  );
}
