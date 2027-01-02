import { PointerIcon } from "lucide-react";

/** 何も選んでいないときに、右の紙の代わりに置く案内。これがある間は、紙を出さない（RightSheet） */
export function EmptyPanel({ children }: { children: React.ReactNode }) {
  return (
    <p
      data-empty-panel
      className="flex flex-col items-center gap-3 px-3 pt-24 pb-6 text-center text-xs leading-relaxed text-muted-foreground"
    >
      <PointerIcon className="size-7 stroke-[1.5] opacity-70" aria-hidden />
      {children}
    </p>
  );
}
